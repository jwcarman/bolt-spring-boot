/*
 * Copyright © 2026 James Carman
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.jwcarman.slack.bolt.autoconfigure;

import org.jwcarman.slack.bolt.core.SlackAppCustomizer;
import org.jwcarman.slack.bolt.core.method.MethodBindingFactory;
import org.jwcarman.slack.bolt.core.parameter.ParameterBindingFactory;
import org.jwcarman.slack.bolt.core.registrar.AnnotationDrivenAppCustomizer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.AnyNestedCondition;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.core.convert.ConversionService;
import org.springframework.core.convert.support.DefaultConversionService;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.util.StringUtils;

import com.slack.api.bolt.App;
import com.slack.api.bolt.AppConfig;
import com.slack.api.bolt.jakarta_servlet.SlackAppServlet;
import com.slack.api.bolt.jakarta_servlet.SlackOAuthAppServlet;
import com.slack.api.bolt.jakarta_socket_mode.SocketModeApp;
import com.slack.api.bolt.service.InstallationService;
import com.slack.api.bolt.service.OAuthStateService;
import com.slack.api.jakarta_socket_mode.JakartaSocketModeClientFactory;

/**
 * Autoconfiguration for the Slack Bolt framework. Creates and configures the Bolt {@link App},
 * connects it to Slack, and applies all {@link SlackAppCustomizer} beans.
 *
 * <p>Activated when {@code slack.signing-secret} or {@code slack.app-token} is present. With an app
 * token, Slack's requests arrive through Socket Mode, otherwise over HTTP. A bot token selects
 * single-team mode, even when the OAuth credentials are set too; a client ID and secret select
 * OAuth mode. An {@link App} or {@link AppConfig} bean of the application replaces the one created
 * here.
 *
 * @see SlackProperties
 * @see SlackAppCustomizer
 */
@AutoConfiguration
@EnableConfigurationProperties(SlackProperties.class)
@Conditional(SlackAutoConfiguration.OnSlack.class)
public class SlackAutoConfiguration {

  private static final Logger log = LoggerFactory.getLogger(SlackAutoConfiguration.class);

  /**
   * Creates the parameter binding factory with the application's conversion service, or the shared
   * default if there is none or no single candidate.
   *
   * @param conversionServiceProvider optional conversion service for parameter type coercion
   * @return the parameter binding factory
   */
  @Bean
  @ConditionalOnMissingBean
  public ParameterBindingFactory parameterBindingFactory(
      ObjectProvider<ConversionService> conversionServiceProvider) {
    return new ParameterBindingFactory(
        conversionServiceProvider.getIfUnique(DefaultConversionService::getSharedInstance));
  }

  /**
   * Creates the method binding factory that delegates to the parameter binding factory.
   *
   * @param parameterBindingFactory the parameter binding factory
   * @return the method binding factory
   */
  @Bean
  @ConditionalOnMissingBean
  public MethodBindingFactory methodBindingFactory(
      ParameterBindingFactory parameterBindingFactory) {
    return new MethodBindingFactory(parameterBindingFactory);
  }

  /** Creates what runs the workflow functions. */
  @Bean
  @ConditionalOnMissingBean
  SlackFunctions slackFunctions() {
    return new SlackFunctions();
  }

  /**
   * Creates the annotation-driven customizer that registers handler methods.
   *
   * @param applicationContext the Spring application context
   * @param methodBindingFactory the factory used to create method bindings
   * @param functions runs the workflow functions
   * @return the annotation-driven customizer
   */
  @Bean
  @ConditionalOnMissingBean
  AnnotationDrivenAppCustomizer annotationDrivenAppCustomizer(
      ApplicationContext applicationContext,
      MethodBindingFactory methodBindingFactory,
      SlackFunctions functions) {
    return new AnnotationDrivenAppCustomizer(
        applicationContext, methodBindingFactory, functions::run);
  }

  /**
   * Creates the Bolt {@link AppConfig} for the mode that the properties select.
   *
   * @param props the Slack configuration properties
   * @param applicationContext the Spring application context, which knows the servlet context path
   * @return the configured {@link AppConfig}
   * @throws IllegalStateException if HTTP has no signing secret or the properties select no mode
   */
  @Bean
  @ConditionalOnMissingBean({App.class, AppConfig.class})
  public AppConfig appConfig(SlackProperties props, ApplicationContext applicationContext) {
    if (!props.usesSocketMode() && !StringUtils.hasText(props.signingSecret())) {
      throw new IllegalStateException(
          "slack.signing-secret is blank. Bolt needs it to verify that requests come from Slack."
              + " Only Socket Mode, which needs slack.app-token, works without it.");
    }
    var hasOAuthCredentials =
        StringUtils.hasText(props.clientId()) && StringUtils.hasText(props.clientSecret());
    if (StringUtils.hasText(props.botToken())) {
      if (hasOAuthCredentials) {
        log.warn("slack.bot-token is set, so slack.client-id and slack.client-secret are ignored");
      }
      return singleTeam(props);
    }
    if (hasOAuthCredentials) {
      if (!applicationContext.containsBean("slackOAuthServlet")) {
        log.warn(
            "Workspaces can't install the app. Its installation page needs a servlet web server,"
                + " which bolt-http-spring-boot-starter brings in.");
      }
      return oauth(props, applicationContext.getApplicationName());
    }
    throw new IllegalStateException(
        "Set slack.bot-token for an app in one workspace, or slack.client-id and"
            + " slack.client-secret for one that workspaces install through OAuth.");
  }

  // Bolt fills in what is left out here from environment variables such as SLACK_CLIENT_ID, so each
  // mode clears the credentials of the other.

  private static AppConfig singleTeam(SlackProperties props) {
    log.info("Configuring Slack Bolt in single-team mode");
    return AppConfig.builder()
        .allEventsApiAutoAckEnabled(props.acknowledgeUnhandledEvents())
        .signingSecret(props.signingSecret())
        .singleTeamBotToken(props.botToken())
        .clientId(null)
        .clientSecret(null)
        .build();
  }

  private static AppConfig oauth(SlackProperties props, String contextPath) {
    log.info("Configuring Slack Bolt in OAuth mode");
    return AppConfig.builder()
        .allEventsApiAutoAckEnabled(props.acknowledgeUnhandledEvents())
        .clientId(props.clientId())
        .clientSecret(props.clientSecret())
        .signingSecret(props.signingSecret())
        .singleTeamBotToken(null)
        .scope(props.oauth().scope())
        .userScope(props.oauth().userScope())
        .appPath(contextPath)
        .oauthInstallPath(props.oauth().installPath())
        .oauthRedirectUriPath(props.oauth().redirectUriPath())
        .oauthCompletionUrl(props.oauth().completionUrl())
        .oauthCancellationUrl(props.oauth().cancellationUrl())
        .build();
  }

  /**
   * Creates the Bolt {@link App}. In OAuth mode it keeps installations and states in the
   * application's {@link InstallationService} and {@link OAuthStateService} beans, if there are
   * any.
   *
   * @param config the Bolt application configuration
   * @param installationService where to keep the tokens of each installation
   * @param oauthStateService how to protect the installation from forged requests
   * @return the {@link App}, to which the customizers are applied once all beans exist
   */
  @Bean
  @ConditionalOnMissingBean
  public App slackApp(
      AppConfig config,
      ObjectProvider<InstallationService> installationService,
      ObjectProvider<OAuthStateService> oauthStateService) {
    var app = new App(config);
    if (config.isDistributedApp()) {
      app.asOAuthApp(true);
      installationService.ifAvailable(app::service);
      oauthStateService.ifAvailable(app::service);
    }
    return app;
  }

  /**
   * Applies the customizers to the {@link App}, whoever created it. This waits until all beans
   * exist, so that controllers and customizers can depend on the {@link App} themselves.
   *
   * @param app the Bolt application
   * @param customizers the customizers to apply
   * @return the callback that applies them
   */
  @Bean
  @Lazy(false)
  public SmartInitializingSingleton slackAppInitializer(
      App app, ObjectProvider<SlackAppCustomizer> customizers) {
    return () -> customizers.orderedStream().forEach(customizer -> customizer.customize(app));
  }

  /** The connection through which Slack sends requests in Socket Mode. */
  @Configuration(proxyBeanMethods = false)
  @ConditionalOnClass(SocketModeApp.class)
  static class SocketModeConfiguration {

    /**
     * Creates the connection. It only opens if there is an app token, which is no condition on this
     * bean: a native image decides those while it is built.
     */
    @Bean
    @Lazy(false)
    @ConditionalOnMissingBean
    SlackSocketConnection slackSocketConnection(App app, SlackProperties props) {
      return new SlackSocketConnection(
          props.usesSocketMode(),
          app,
          props.socketMode().concurrency(),
          () -> JakartaSocketModeClientFactory.create(app.slack(), props.appToken()));
    }
  }

  /** Explains what is missing, rather than leaving Slack's requests unanswered. */
  @Configuration(proxyBeanMethods = false)
  @ConditionalOnMissingClass("com.slack.api.bolt.jakarta_socket_mode.SocketModeApp")
  static class NoSocketModeConfiguration {

    @Bean
    @Lazy(false)
    SmartInitializingSingleton slackSocketModeCheck(SlackProperties props) {
      return () -> {
        if (props.usesSocketMode()) {
          throw new IllegalStateException(
              "slack.app-token selects Socket Mode, which needs bolt-socket-spring-boot-starter.");
        }
      };
    }
  }

  /** The servlets that receive Slack's requests. */
  @Configuration(proxyBeanMethods = false)
  @ConditionalOnClass(SlackAppServlet.class)
  @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
  static class ServletConfiguration {

    /**
     * Registers the Slack events servlet at the configured events path. Socket Mode does not use
     * it.
     *
     * @param app the Bolt application
     * @param props the Slack configuration properties
     * @return the servlet registration bean
     */
    @Bean
    @ConditionalOnMissingBean(name = "slackEventsServlet")
    public ServletRegistrationBean<SlackAppServlet> slackEventsServlet(
        App app, SlackProperties props) {
      var registration =
          new ServletRegistrationBean<>(new SlackAppServlet(app), props.eventsPath());
      registration.setEnabled(!props.usesSocketMode());
      return registration;
    }

    /**
     * Registers the Slack OAuth servlet at the configured install and redirect paths.
     *
     * @param app the Bolt application
     * @param props the Slack configuration properties
     * @return the servlet registration bean
     */
    @Bean
    @Conditional(OnOAuthMode.class)
    @ConditionalOnMissingBean(name = "slackOAuthServlet")
    public ServletRegistrationBean<SlackOAuthAppServlet> slackOAuthServlet(
        App app, SlackProperties props) {
      return new ServletRegistrationBean<>(
          new SlackOAuthAppServlet(app),
          props.oauth().installPath(),
          props.oauth().redirectUriPath());
    }
  }

  /** Matches when the properties say how Slack's requests arrive. */
  static class OnSlack extends AnyNestedCondition {

    OnSlack() {
      super(ConfigurationPhase.PARSE_CONFIGURATION);
    }

    @ConditionalOnProperty(prefix = "slack", name = "signing-secret")
    interface OnHttp {}

    @ConditionalOnProperty(prefix = "slack", name = "app-token")
    interface OnSocketMode {}
  }

  /** Matches when the properties select OAuth mode. */
  static class OnOAuthMode implements Condition {

    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
      return hasText(context, "slack.client-id")
          && hasText(context, "slack.client-secret")
          && !hasText(context, "slack.bot-token");
    }

    private static boolean hasText(ConditionContext context, String property) {
      return StringUtils.hasText(context.getEnvironment().getProperty(property));
    }
  }
}
