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
package org.jwcarman.slack.bolt.test;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.jwcarman.slack.bolt.annotation.Event;
import org.jwcarman.slack.bolt.annotation.Message;
import org.jwcarman.slack.bolt.annotation.SlackController;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

import com.slack.api.bolt.AppConfig;
import com.slack.api.bolt.response.Response;
import com.slack.api.model.event.AppMentionEvent;
import com.slack.api.model.event.ReactionAddedEvent;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class UnhandledEventsIT {

  @Configuration(proxyBeanMethods = false)
  @EnableAutoConfiguration
  @Import(Handlers.class)
  static class Application {}

  @SlackController
  static class Handlers {
    @Message("hello")
    void hello() {
      // only its pattern counts
    }

    @Event(AppMentionEvent.class)
    Response unavailable() {
      return Response.error(503);
    }

    @Event(ReactionAddedEvent.class)
    void broken() {
      throw new IllegalStateException("Slack has to send this again");
    }
  }

  @Nested
  @AutoConfigureMockSlack
  @SpringBootTest(
      classes = Application.class,
      webEnvironment = WebEnvironment.RANDOM_PORT,
      properties = {"slack.signing-secret=secret", "slack.bot-token=xoxb-test"})
  class By_default {

    @Autowired private SlackSender sender;

    @Test
    void are_acknowledged() {
      assertThat(sender.message("hello").status()).isEqualTo(200);
      assertThat(sender.message("lunch?").status()).isEqualTo(200);
    }

    @Test
    void include_those_whose_handler_returns_another_status() {
      assertThat(sender.mention("anyone there?").status()).isEqualTo(200);
    }

    @Test
    void do_not_include_those_whose_handler_throws() {
      var reaction = "{\"type\": \"reaction_added\", \"user\": \"U1\"}";

      assertThat(sender.event(reaction).status()).isEqualTo(500);
    }

    @Test
    void do_not_include_commands() {
      assertThat(sender.command("/unknown").status()).isEqualTo(404);
    }
  }

  @Nested
  @AutoConfigureMockSlack
  @SpringBootTest(
      classes = Application.class,
      webEnvironment = WebEnvironment.RANDOM_PORT,
      properties = {
        "slack.signing-secret=secret",
        "slack.bot-token=xoxb-test",
        "slack.acknowledge-unhandled-events=false"
      })
  class If_the_property_is_false {

    @Autowired private SlackSender sender;

    @Test
    void get_status_404() {
      assertThat(sender.message("hello").status()).isEqualTo(200);
      assertThat(sender.message("lunch?").status()).isEqualTo(404);
    }
  }

  @ParameterizedTest
  @CsvSource({"true", "false"})
  void follow_the_property_in_OAuth_mode(boolean acknowledged) {
    new ApplicationContextRunner()
        .withUserConfiguration(Application.class)
        .withPropertyValues(
            "slack.signing-secret=secret",
            "slack.client-id=1.2",
            "slack.client-secret=secret",
            "slack.acknowledge-unhandled-events=" + acknowledged)
        .run(
            context ->
                assertThat(context.getBean(AppConfig.class).isAllEventsApiAutoAckEnabled())
                    .isEqualTo(acknowledged));
  }
}
