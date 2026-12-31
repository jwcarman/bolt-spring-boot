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

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.AbstractApplicationContextRunner;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.annotation.Bean;

import com.slack.api.Slack;
import com.slack.api.SlackConfig;
import com.slack.api.bolt.App;
import com.slack.api.bolt.AppConfig;
import com.slack.api.bolt.jakarta_servlet.SlackAppServlet;
import com.slack.api.bolt.jakarta_socket_mode.SocketModeApp;
import com.sun.net.httpserver.HttpServer;

/** Which way to Slack the properties and the class path select. */
@ExtendWith(OutputCaptureExtension.class)
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class SocketModeSelectionTest {

  private static final String APP_TOKEN = "slack.app-token=xapp-test";
  private static final String BOT_TOKEN = "slack.bot-token=xoxb-test";
  private static final String SECRET = "slack.signing-secret=secret";

  private final WebApplicationContextRunner web =
      new WebApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(SlackAutoConfiguration.class))
          .withPropertyValues(BOT_TOKEN);

  /** Replaces the connection, so that nothing calls Slack. */
  static class NoConnection {
    @Bean
    SlackSocketConnection slackSocketConnection() {
      return new SlackSocketConnection(false, null, 1, () -> null);
    }
  }

  @Test
  void an_app_token_connects_instead_of_listening() {
    web.withUserConfiguration(NoConnection.class)
        .withPropertyValues(APP_TOKEN)
        .run(
            context -> {
              assertThat(context).hasNotFailed().hasSingleBean(App.class);
              assertThat(context.getBean(ServletRegistrationBean.class).isEnabled()).isFalse();
            });
  }

  /** Answers in place of Slack, but with the URL of a WebSocket that nobody listens to. */
  static class SlackWithoutWebSocket {
    @Bean
    SlackServer slackServer() throws IOException {
      var server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
      server.createContext(
          "/apps.connections.open",
          exchange -> {
            try (exchange) {
              var body = "{\"ok\": true, \"url\": \"ws://localhost:1\"}".getBytes(UTF_8);
              exchange.getResponseHeaders().add("Content-Type", "application/json");
              exchange.sendResponseHeaders(200, body.length);
              exchange.getResponseBody().write(body);
            }
          });
      server.start();
      return new SlackServer(server);
    }

    @Bean
    AppConfig appConfig(SlackServer slack) {
      var client = new SlackConfig();
      client.setMethodsEndpointUrlPrefix(
          "http://localhost:%d/".formatted(slack.server().getAddress().getPort()));
      return AppConfig.builder().slack(Slack.getInstance(client)).build();
    }
  }

  record SlackServer(HttpServer server) implements AutoCloseable {
    @Override
    public void close() {
      server.stop(0);
    }
  }

  @Test
  void the_application_does_not_start_when_the_WebSocket_does_not_open() {
    web.withUserConfiguration(SlackWithoutWebSocket.class)
        .withPropertyValues(APP_TOKEN)
        .run(
            context ->
                assertThat(context)
                    .getFailure()
                    .hasStackTraceContaining("The WebSocket did not open"));
  }

  @Test
  void an_app_token_needs_no_web_server() {
    new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(SlackAutoConfiguration.class))
        .withUserConfiguration(NoConnection.class)
        .withClassLoader(new FilteredClassLoader(SlackAppServlet.class))
        .withPropertyValues(BOT_TOKEN, APP_TOKEN)
        .run(context -> assertThat(context).hasNotFailed().hasSingleBean(App.class));
  }

  @Test
  void without_an_app_token_the_application_listens() {
    web.withPropertyValues(SECRET)
        .run(
            context -> {
              assertThat(context).hasNotFailed();
              assertThat(context.getBean(ServletRegistrationBean.class).isEnabled()).isTrue();
              assertThat(context.getBean(SlackSocketConnection.class).isRunning()).isFalse();
            });
  }

  @Test
  void a_blank_app_token_selects_HTTP() {
    web.withPropertyValues(SECRET, "slack.app-token=")
        .run(
            context ->
                assertThat(context.getBean(SlackSocketConnection.class).isRunning()).isFalse());
  }

  @Test
  void warns_when_nobody_can_install_the_app(CapturedOutput output) {
    oauth(new ApplicationContextRunner())
        .run(context -> assertThat(context).hasNotFailed().hasSingleBean(App.class));

    assertThat(output).contains("Workspaces can't install the app");
  }

  @Test
  void does_not_warn_when_the_installation_page_exists(CapturedOutput output) {
    oauth(new WebApplicationContextRunner())
        .run(context -> assertThat(context).hasNotFailed().hasBean("slackOAuthServlet"));

    assertThat(output).doesNotContain("Workspaces can't install the app");
  }

  private static <T extends AbstractApplicationContextRunner<T, ?, ?>> T oauth(T runner) {
    return runner
        .withConfiguration(AutoConfigurations.of(SlackAutoConfiguration.class))
        .withUserConfiguration(NoConnection.class)
        .withPropertyValues(APP_TOKEN, "slack.client-id=id", "slack.client-secret=secret");
  }

  @Test
  void an_app_token_without_the_client_names_the_starter() {
    web.withClassLoader(new FilteredClassLoader(SocketModeApp.class))
        .withPropertyValues(APP_TOKEN)
        .run(
            context ->
                assertThat(context)
                    .getFailure()
                    .hasMessageContaining("bolt-socket-spring-boot-starter"));
  }

  @Test
  void HTTP_does_without_the_client() {
    web.withClassLoader(new FilteredClassLoader(SocketModeApp.class))
        .withPropertyValues(SECRET)
        .run(context -> assertThat(context).hasNotFailed().hasBean("slackEventsServlet"));
  }
}
