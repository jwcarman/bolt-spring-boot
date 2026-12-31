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

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.jwcarman.slack.bolt.core.SlackAppCustomizer;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Bean;

import com.slack.api.bolt.App;
import com.slack.api.bolt.AppConfig;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class SlackAutoConfigurationTest {

  private final WebApplicationContextRunner contextRunner =
      new WebApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(SlackAutoConfiguration.class))
          .withPropertyValues(
              "slack.client-id=test-client-id",
              "slack.client-secret=test-client-secret",
              "slack.signing-secret=test-signing-secret",
              "slack.oauth.scope=chat:write");

  @Test
  void creates_app_config_bean() {
    contextRunner.run(
        context -> {
          assertThat(context).hasSingleBean(AppConfig.class);
          AppConfig config = context.getBean(AppConfig.class);
          assertThat(config.getClientId()).isEqualTo("test-client-id");
          assertThat(config.getClientSecret()).isEqualTo("test-client-secret");
          assertThat(config.getSigningSecret()).isEqualTo("test-signing-secret");
          assertThat(config.getScope()).isEqualTo("chat:write");
        });
  }

  @Test
  void creates_app_bean() {
    contextRunner.run(context -> assertThat(context).hasSingleBean(App.class));
  }

  @Test
  void applies_customizers() {
    contextRunner
        .withUserConfiguration(CustomizerConfig.class)
        .run(
            context -> {
              assertThat(context).hasSingleBean(App.class);
              assertThat(CustomizerConfig.customized).isTrue();
            });
  }

  @Test
  void registers_event_servlet() {
    contextRunner.run(context -> assertThat(context).hasBean("slackEventsServlet"));
  }

  @Test
  void registers_OAuth_servlet() {
    contextRunner.run(context -> assertThat(context).hasBean("slackOAuthServlet"));
  }

  // --- Single-team mode ---

  private final WebApplicationContextRunner singleTeamRunner =
      new WebApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(SlackAutoConfiguration.class))
          .withPropertyValues(
              "slack.bot-token=xoxb-test-token", "slack.signing-secret=test-signing-secret");

  @Test
  void single_team_mode_creates_app_bean() {
    singleTeamRunner.run(context -> assertThat(context).hasSingleBean(App.class));
  }

  @Test
  void single_team_mode_creates_app_config_with_bot_token() {
    singleTeamRunner.run(
        context -> {
          AppConfig config = context.getBean(AppConfig.class);
          assertThat(config.getSingleTeamBotToken()).isEqualTo("xoxb-test-token");
          assertThat(config.getSigningSecret()).isEqualTo("test-signing-secret");
        });
  }

  @Test
  void single_team_mode_registers_events_servlet() {
    singleTeamRunner.run(context -> assertThat(context).hasBean("slackEventsServlet"));
  }

  @Test
  void single_team_mode_does_not_register_OAuth_servlet() {
    singleTeamRunner.run(context -> assertThat(context).doesNotHaveBean("slackOAuthServlet"));
  }

  @Test
  void does_not_create_beans_without_required_properties() {
    new WebApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(SlackAutoConfiguration.class))
        .run(context -> assertThat(context).doesNotHaveBean(App.class));
  }

  static class CustomizerConfig {
    static boolean customized = false;

    @Bean
    SlackAppCustomizer testCustomizer() {
      return app -> customized = true;
    }
  }
}
