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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.jwcarman.slack.bolt.annotation.SlackController;
import org.jwcarman.slack.bolt.annotation.SlashCommand;
import org.jwcarman.slack.bolt.annotation.ViewSubmission;
import org.jwcarman.slack.bolt.annotation.bind.Block;
import org.jwcarman.slack.bolt.annotation.bind.CommandText;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.validation.annotation.Validated;

import com.slack.api.bolt.App;
import com.slack.api.bolt.AppConfig;
import com.slack.api.bolt.request.RequestHeaders;
import com.slack.api.bolt.request.builtin.SlashCommandRequest;
import com.slack.api.bolt.request.builtin.ViewSubmissionRequest;

/** Spring's method validation applies to handlers as it does to any bean. */
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class ValidationTest {

  private static final List<Object> RECEIVED = new ArrayList<>();
  private static final RequestHeaders NO_HEADERS = new RequestHeaders(Map.of());

  private final WebApplicationContextRunner runner =
      new WebApplicationContextRunner()
          .withConfiguration(
              AutoConfigurations.of(
                  SlackAutoConfiguration.class, ValidationAutoConfiguration.class))
          .withPropertyValues("slack.signing-secret=secret")
          .withUserConfiguration(Application.class);

  record Ticket(@NotBlank String title) {}

  @Validated
  @SlackController
  static class Tickets {
    @SlashCommand("/ticket")
    void command(@CommandText @Size(min = 3) String text) {
      RECEIVED.add(text);
    }

    @ViewSubmission("ticket")
    void submitted(@Block("ticket") @Valid Ticket ticket) {
      RECEIVED.add(ticket);
    }
  }

  static class Application {
    @Bean
    App app() {
      return new App(AppConfig.builder().signingSecret("secret").build(), new ArrayList<>());
    }

    @Bean
    Tickets tickets() {
      return new Tickets();
    }
  }

  @Test
  void a_valid_request_reaches_the_handler() {
    RECEIVED.clear();
    runner.run(
        context -> {
          var app = context.getBean(App.class);
          app.run(new SlashCommandRequest("command=/ticket&text=printer", NO_HEADERS));
          app.run(ticket("\"Printer\""));

          assertThat(RECEIVED).containsExactly("printer", new Ticket("Printer"));
        });
  }

  @Test
  void an_invalid_value_or_record_does_not() {
    RECEIVED.clear();
    runner.run(
        context -> {
          var app = context.getBean(App.class);
          var command = new SlashCommandRequest("command=/ticket&text=x", NO_HEADERS);
          var submission = ticket("null");

          assertThatThrownBy(() -> app.run(command))
              .isInstanceOf(ConstraintViolationException.class);
          assertThatThrownBy(() -> app.run(submission))
              .isInstanceOf(ConstraintViolationException.class)
              .hasMessageContaining("title");
          assertThat(RECEIVED).isEmpty();
        });
  }

  private static ViewSubmissionRequest ticket(String title) {
    var payload =
        """
        {"user":{"id":"U1"},"view":{"callback_id":"ticket","state":{"values":{"ticket":{\
        "title":{"type":"plain_text_input","value":%s}}}}}}"""
            .formatted(title);
    return new ViewSubmissionRequest(payload, payload, NO_HEADERS);
  }
}
