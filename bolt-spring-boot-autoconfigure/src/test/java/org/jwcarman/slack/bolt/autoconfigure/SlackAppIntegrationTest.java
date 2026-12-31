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
import org.jwcarman.slack.bolt.annotation.SlackController;
import org.jwcarman.slack.bolt.annotation.SlashCommand;
import org.jwcarman.slack.bolt.annotation.bind.CommandText;
import org.jwcarman.slack.bolt.annotation.bind.UserId;
import org.jwcarman.slack.bolt.core.SlackAppCustomizer;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Bean;

import com.slack.api.bolt.App;
import com.slack.api.bolt.context.builtin.SlashCommandContext;
import com.slack.api.bolt.request.builtin.SlashCommandRequest;
import com.slack.api.bolt.response.Response;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class SlackAppIntegrationTest {

  private final WebApplicationContextRunner contextRunner =
      new WebApplicationContextRunner()
          .withConfiguration(AutoConfigurations.of(SlackAutoConfiguration.class))
          .withPropertyValues(
              "slack.client-id=test-client-id",
              "slack.client-secret=test-client-secret",
              "slack.signing-secret=test-signing-secret",
              "slack.oauth.scope=chat:write,commands");

  @Test
  void full_auto_configuration_with_annotated_handlers() {
    contextRunner
        .withUserConfiguration(TestHandlers.class)
        .run(
            context -> {
              assertThat(context).hasSingleBean(App.class);
              assertThat(context).hasSingleBean(SlackProperties.class);
              assertThat(context).hasBean("slackEventsServlet");
              assertThat(context).hasBean("slackOAuthServlet");
              assertThat(context).hasBean("annotationDrivenAppCustomizer");
            });
  }

  @Test
  void custom_servlet_paths() {
    contextRunner
        .withPropertyValues(
            "slack.events-path=/custom/events",
            "slack.oauth.install-path=/custom/install",
            "slack.oauth.redirect-uri-path=/custom/redirect")
        .run(
            context -> {
              assertThat(context).hasSingleBean(App.class);
              SlackProperties props = context.getBean(SlackProperties.class);
              assertThat(props.eventsPath()).isEqualTo("/custom/events");
              assertThat(props.oauth().installPath()).isEqualTo("/custom/install");
              assertThat(props.oauth().redirectUriPath()).isEqualTo("/custom/redirect");
            });
  }

  @Test
  void programmatic_customizer_works_alongside_annotations() {
    contextRunner
        .withUserConfiguration(TestHandlers.class, ProgrammaticCustomizerConfig.class)
        .run(
            context -> {
              assertThat(context).hasSingleBean(App.class);
              assertThat(ProgrammaticCustomizerConfig.customized).isTrue();
            });
  }

  @Test
  void annotated_only_parameters_register_successfully() {
    contextRunner
        .withUserConfiguration(AnnotatedOnlyHandlers.class)
        .run(
            context -> {
              assertThat(context).hasSingleBean(App.class);
              assertThat(context).hasBean("annotationDrivenAppCustomizer");
            });
  }

  @Test
  void mixed_annotated_and_raw_parameters_register_successfully() {
    contextRunner
        .withUserConfiguration(MixedHandlers.class)
        .run(
            context -> {
              assertThat(context).hasSingleBean(App.class);
              assertThat(context).hasBean("annotationDrivenAppCustomizer");
            });
  }

  @SlackController
  static class TestHandlers {
    @SlashCommand("/hello")
    public Response hello(SlashCommandRequest req, SlashCommandContext ctx) {
      return ctx.ack("Hello!");
    }
  }

  @SlackController
  static class AnnotatedOnlyHandlers {
    @SlashCommand("/annotated")
    public Response handle(@CommandText String text, @UserId String userId) {
      return new Response();
    }
  }

  @SlackController
  static class MixedHandlers {
    @SlashCommand("/mixed")
    public Response handle(@CommandText String text, SlashCommandContext ctx) {
      return new Response();
    }
  }

  static class ProgrammaticCustomizerConfig {
    static boolean customized = false;

    @Bean
    SlackAppCustomizer testCustomizer() {
      return app -> customized = true;
    }
  }
}
