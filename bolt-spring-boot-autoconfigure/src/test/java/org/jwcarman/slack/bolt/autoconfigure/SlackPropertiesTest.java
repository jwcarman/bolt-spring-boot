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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;
import org.springframework.test.context.TestPropertySource;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@SpringBootTest(classes = SlackPropertiesTest.Config.class)
@TestPropertySource(
    properties = {
      "slack.client-id=test-client-id",
      "slack.client-secret=test-client-secret",
      "slack.signing-secret=test-signing-secret",
      "slack.oauth.scope=chat:write,commands",
      "slack.oauth.user-scope=identity.basic",
      "slack.events-path=/custom/events",
      "slack.acknowledge-unhandled-events=false",
      "slack.oauth.install-path=/custom/install",
      "slack.oauth.redirect-uri-path=/custom/redirect",
      "slack.bot-token=xoxb-test-token",
      "slack.app-token=xapp-test-token",
      "slack.socket-mode.concurrency=3",
      "slack.oauth.completion-url=https://example.com/done",
      "slack.oauth.cancellation-url=https://example.com/cancel"
    })
class SlackPropertiesTest {

  @EnableConfigurationProperties(SlackProperties.class)
  static class Config {}

  @Autowired private SlackProperties properties;

  @Test
  void binds_all_properties() {
    assertThat(properties.clientId()).isEqualTo("test-client-id");
    assertThat(properties.clientSecret()).isEqualTo("test-client-secret");
    assertThat(properties.signingSecret()).isEqualTo("test-signing-secret");
    assertThat(properties.oauth().scope()).isEqualTo("chat:write,commands");
    assertThat(properties.oauth().userScope()).isEqualTo("identity.basic");
    assertThat(properties.eventsPath()).isEqualTo("/custom/events");
    assertThat(properties.acknowledgeUnhandledEvents()).isFalse();
    assertThat(properties.oauth().installPath()).isEqualTo("/custom/install");
    assertThat(properties.oauth().redirectUriPath()).isEqualTo("/custom/redirect");
    assertThat(properties.oauth().completionUrl()).isEqualTo("https://example.com/done");
    assertThat(properties.appToken()).isEqualTo("xapp-test-token");
    assertThat(properties.socketMode().concurrency()).isEqualTo(3);
    assertThat(properties.botToken()).isEqualTo("xoxb-test-token");
    assertThat(properties.oauth().cancellationUrl()).isEqualTo("https://example.com/cancel");
  }

  @Test
  void has_defaults() {
    var defaults =
        new Binder(new MapConfigurationPropertySource())
            .bindOrCreate("slack", SlackProperties.class);

    assertThat(defaults.eventsPath()).isEqualTo("/slack/events");
    assertThat(defaults.acknowledgeUnhandledEvents()).isTrue();
    assertThat(defaults.socketMode().concurrency()).isEqualTo(10);
    assertThat(defaults.oauth().installPath()).isEqualTo("/slack/install");
    assertThat(defaults.oauth().redirectUriPath()).isEqualTo("/slack/oauth_redirect");
  }

  @Test
  void binds_environment_variables() {
    var environment = new StandardEnvironment();
    environment
        .getPropertySources()
        .replace(
            StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
            new SystemEnvironmentPropertySource(
                StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                Map.of(
                    "SLACK_BOT_TOKEN", "xoxb-env",
                    "SLACK_OAUTH_SCOPE", "commands",
                    "SLACK_OAUTH_USER_SCOPE", "identify",
                    "SLACK_OAUTH_INSTALL_PATH", "/env/install",
                    "SLACK_OAUTH_REDIRECT_URI_PATH", "/env/redirect")));

    var bound = Binder.get(environment).bindOrCreate("slack", SlackProperties.class);

    assertThat(bound.botToken()).isEqualTo("xoxb-env");
    assertThat(bound.oauth())
        .isEqualTo(
            new SlackProperties.Oauth(
                "commands", "identify", "/env/install", "/env/redirect", null, null));
  }

  @Test
  void handles_at_least_one_request_at_a_time() {
    assertThat(new SlackProperties.SocketMode(1).concurrency()).isEqualTo(1);
    assertThatThrownBy(() -> new SlackProperties.SocketMode(0))
        .hasMessageContaining("slack.socket-mode.concurrency");
  }

  @Test
  void a_credential_needs_its_variable() {
    assertThat(List.of("app-token", "bot-token", "signing-secret", "client-id", "client-secret"))
        .allSatisfy(
            name -> {
              var environment = new StandardEnvironment();
              environment
                  .getPropertySources()
                  .addFirst(
                      new MapPropertySource(
                          "test", Map.of("slack." + name, "${NO_SUCH_VARIABLE}")));
              var binder = Binder.get(environment);

              assertThatThrownBy(() -> binder.bindOrCreate("slack", SlackProperties.class))
                  .rootCause()
                  .hasMessage(
                      "slack.%s needs ${NO_SUCH_VARIABLE}, which is not set. Set it as an"
                          + " environment variable or property.",
                      name);
            });
  }

  @Test
  void a_credential_is_not_printed_with_its_missing_variable() {
    var source =
        new MapConfigurationPropertySource(
            Map.of("slack.bot-token", "xoxb-secret-${NO_SUCH_VARIABLE}"));
    var binder = new Binder(source);

    assertThatThrownBy(() -> binder.bindOrCreate("slack", SlackProperties.class))
        .rootCause()
        .hasMessageContaining("${NO_SUCH_VARIABLE}")
        .hasMessageNotContaining("xoxb-secret");
  }

  @Test
  void does_not_print_its_secrets() {
    assertThat(properties)
        .asString()
        .contains("/custom/events", "/custom/install")
        .doesNotContain("test-client-secret", "test-signing-secret", "xoxb-test-token");
  }
}
