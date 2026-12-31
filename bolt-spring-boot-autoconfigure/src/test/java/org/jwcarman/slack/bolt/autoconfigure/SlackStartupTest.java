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

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.jwcarman.slack.bolt.annotation.SlackController;
import org.jwcarman.slack.bolt.annotation.SlashCommand;
import org.springframework.boot.LazyInitializationBeanFactoryPostProcessor;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.core.convert.ConversionService;
import org.springframework.core.convert.support.DefaultConversionService;

import com.slack.api.bolt.App;
import com.slack.api.bolt.AppConfig;
import com.slack.api.bolt.Initializer;
import com.slack.api.bolt.request.RequestHeaders;
import com.slack.api.bolt.request.builtin.SlashCommandRequest;
import com.slack.api.bolt.service.InstallationService;
import com.slack.api.bolt.service.OAuthStateService;
import com.slack.api.bolt.service.builtin.ClientOnlyOAuthStateService;
import com.slack.api.bolt.service.builtin.FileInstallationService;

/** How the application starts with different properties and beans of its own. */
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class SlackStartupTest {

  private static final String SECRET = "slack.signing-secret=secret";
  private static final String BOT_TOKEN = "slack.bot-token=xoxb-test";
  private static final String[] OAUTH = {"slack.client-id=id", "slack.client-secret=client-secret"};

  private final WebApplicationContextRunner runner =
      new WebApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(SlackAutoConfiguration.class))
          .withPropertyValues(SECRET);

  @Nested
  class The_properties {

    @Test
    void of_both_modes_select_single_team_mode() {
      runner
          .withPropertyValues(BOT_TOKEN)
          .withPropertyValues(OAUTH)
          .run(
              context -> {
                assertThat(context).hasNotFailed().doesNotHaveBean("slackOAuthServlet");
                var config = context.getBean(AppConfig.class);
                assertThat(config.getSingleTeamBotToken()).isEqualTo("xoxb-test");
                assertThat(config.isDistributedApp()).isFalse();
              });
    }

    @Test
    void with_a_blank_bot_token_select_OAuth_mode() {
      runner
          .withPropertyValues("slack.bot-token=")
          .withPropertyValues(OAUTH)
          .run(
              context -> {
                assertThat(context).hasNotFailed().hasBean("slackOAuthServlet");
                assertThat(context.getBean(AppConfig.class).isDistributedApp()).isTrue();
              });
    }

    @Test
    void of_neither_mode_fail_with_the_ones_to_set() {
      runner.run(
          context ->
              assertThat(context)
                  .getFailure()
                  .rootCause()
                  .hasMessageContainingAll(
                      "slack.bot-token", "slack.client-id", "slack.client-secret"));
    }

    @Test
    void with_a_client_ID_but_no_client_secret_fail() {
      runner
          .withPropertyValues("slack.client-id=id")
          .run(
              context ->
                  assertThat(context)
                      .getFailure()
                      .rootCause()
                      .hasMessageContaining("slack.client-secret"));
    }

    @Test
    void with_a_blank_signing_secret_fail() {
      runner
          .withPropertyValues("slack.signing-secret=", BOT_TOKEN)
          .run(
              context ->
                  assertThat(context)
                      .getFailure()
                      .rootCause()
                      .hasMessageContaining("slack.signing-secret"));
    }
  }

  static class OwnApp {
    @Bean
    App myApp() {
      return new App(AppConfig.builder().signingSecret("mine").build(), new ArrayList<>());
    }

    @Bean
    Commands commands() {
      return new Commands();
    }
  }

  static class OwnAppConfig {
    @Bean
    AppConfig myConfig() {
      return AppConfig.builder().signingSecret("mine").singleTeamBotToken("xoxb-mine").build();
    }
  }

  static class TwoConversionServices {
    @Bean
    ConversionService one() {
      return new DefaultConversionService();
    }

    @Bean
    ConversionService two() {
      return new DefaultConversionService();
    }
  }

  /** Bolt asks a service for its initializer when it is told to use it. */
  static class OwnOAuthServices {
    private static final List<String> USED = new ArrayList<>();

    @Bean
    InstallationService installations() {
      return new FileInstallationService(new AppConfig()) {
        @Override
        public Initializer initializer() {
          USED.add("installations");
          return super.initializer();
        }
      };
    }

    @Bean
    OAuthStateService states() {
      return new ClientOnlyOAuthStateService() {
        @Override
        public Initializer initializer() {
          USED.add("states");
          return super.initializer();
        }
      };
    }
  }

  @SlackController
  static class Commands {
    @SlashCommand("/own")
    String own() {
      return "called";
    }
  }

  @SlackController
  static class NeedsTheApp {
    private final App app;

    NeedsTheApp(App app) {
      this.app = app;
    }

    @SlashCommand("/app")
    String app() {
      return app.status().name();
    }
  }

  @Nested
  class A_bean_of_the_application {

    @Test
    void replaces_the_app_and_still_gets_the_handlers() {
      runner
          .withUserConfiguration(OwnApp.class)
          .run(
              context -> {
                assertThat(context).hasNotFailed().hasSingleBean(App.class);
                var response =
                    context
                        .getBean(App.class)
                        .run(new SlashCommandRequest("command=/own", new RequestHeaders(Map.of())));
                assertThat(response.getBody()).contains("called");
              });
    }

    @Test
    void replaces_the_configuration() {
      runner
          .withUserConfiguration(OwnAppConfig.class)
          .run(
              context -> {
                assertThat(context).hasNotFailed().hasSingleBean(AppConfig.class);
                assertThat(context.getBean(App.class).config().getSigningSecret())
                    .isEqualTo("mine");
              });
    }

    @Test
    void can_be_a_second_conversion_service() {
      runner
          .withPropertyValues(BOT_TOKEN)
          .withUserConfiguration(TwoConversionServices.class)
          .run(context -> assertThat(context).hasNotFailed());
    }

    @Test
    void can_be_a_controller_that_injects_the_app() {
      runner
          .withPropertyValues(BOT_TOKEN)
          .withUserConfiguration(NeedsTheApp.class)
          .run(context -> assertThat(context).hasNotFailed());
    }

    @Test
    void stores_the_installations_and_the_OAuth_state() {
      OwnOAuthServices.USED.clear();
      runner
          .withPropertyValues(OAUTH)
          .withUserConfiguration(OwnOAuthServices.class)
          .run(
              context -> {
                assertThat(context).hasNotFailed();
                assertThat(OwnOAuthServices.USED)
                    .containsExactlyInAnyOrder("installations", "states");
              });
    }
  }

  @Nested
  class The_handlers {

    @Test
    void are_registered_when_beans_are_lazy() {
      runner
          .withUserConfiguration(OwnApp.class)
          .withInitializer(
              context ->
                  context.addBeanFactoryPostProcessor(
                      new LazyInitializationBeanFactoryPostProcessor()))
          .run(
              context -> {
                var response =
                    context
                        .getBean(App.class)
                        .run(new SlashCommandRequest("command=/own", new RequestHeaders(Map.of())));
                assertThat(response.getBody()).contains("called");
              });
    }

    @Test
    void are_registered_without_a_web_server() {
      new ApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(SlackAutoConfiguration.class))
          .withPropertyValues(SECRET, BOT_TOKEN)
          .run(
              context ->
                  assertThat(context)
                      .hasNotFailed()
                      .hasSingleBean(App.class)
                      .doesNotHaveBean("slackEventsServlet"));
    }
  }
}
