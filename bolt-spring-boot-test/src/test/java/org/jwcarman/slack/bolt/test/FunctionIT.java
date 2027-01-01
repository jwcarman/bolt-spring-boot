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

import java.io.IOException;
import java.util.Map;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.jwcarman.slack.bolt.annotation.BlockAction;
import org.jwcarman.slack.bolt.annotation.Function;
import org.jwcarman.slack.bolt.annotation.SlackController;
import org.jwcarman.slack.bolt.annotation.bind.ActionValue;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;

import com.slack.api.bolt.context.builtin.ActionContext;
import com.slack.api.bolt.context.builtin.EventContext;
import com.slack.api.methods.SlackApiException;

/** An application with workflow functions, over HTTP. */
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@AutoConfigureMockSlack
@ExtendWith(OutputCaptureExtension.class)
@SpringBootTest(
    classes = FunctionIT.Application.class,
    webEnvironment = WebEnvironment.RANDOM_PORT,
    properties = {"slack.signing-secret=secret", "slack.bot-token=xoxb-test"})
class FunctionIT {

  @EnableAutoConfiguration
  @Import(Functions.class)
  static class Application {}

  record Ticket(String ticketId) {}

  @SlackController
  static class Functions {
    @Function("create-ticket")
    Ticket create(String title, int priority) {
      if (title.isBlank()) {
        throw new IllegalArgumentException("A ticket needs a title");
      }
      return new Ticket(title + "-" + priority);
    }

    @Function(value = "approve", completesLater = true)
    void approve(String document, EventContext context) throws IOException, SlackApiException {
      context.client().chatPostMessage(message -> message.channel("C1").text(document));
    }

    @BlockAction("approved")
    void approved(@ActionValue String document, ActionContext context)
        throws IOException, SlackApiException {
      context.complete(Map.of("approved", document));
    }
  }

  @Autowired private SlackSender sender;
  @Autowired private MockSlack slack;

  @Test
  void a_function_completes_with_its_outputs() {
    var reply =
        sender.runFunction("create-ticket", "{\"title\": \"TP\", \"priority\": 2}", "ticket_id");

    assertThat(reply.status()).isEqualTo(200);
    var call = slack.awaitCall("functions.completeSuccess");
    assertThat(call.parameter("function_execution_id"))
        .isEqualTo(SlackSender.FUNCTION_EXECUTION_ID);
    assertThat(call.parameter("outputs")).isEqualTo("{\"ticket_id\":\"TP-2\"}");
    assertThat(call.token()).isEqualTo("xwfp-1");
  }

  @Test
  void a_function_fails_with_an_exception(CapturedOutput output) {
    sender.runFunction("create-ticket", "{\"title\": \"\", \"priority\": 2}", "ticket_id");

    assertThat(slack.awaitCall("functions.completeError").parameter("error"))
        .startsWith("Something went wrong");
    assertThat(slack.calls("functions.completeSuccess")).isEmpty();
    assertThat(output).contains("IllegalArgumentException: A ticket needs a title", "\tat ");
  }

  @Test
  void a_failure_that_explains_itself_takes_one_line_in_the_log(CapturedOutput output) {
    sender.runFunction("create-ticket", "{\"title\": \"TP\"}", "ticket_id");

    var error = slack.awaitCall("functions.completeError").parameter("error");
    assertThat(output)
        .contains("The workflow function 'create-ticket' failed: " + error)
        .doesNotContain("\tat ");
  }

  @Test
  void a_button_can_complete_a_function() {
    sender.runFunction("approve", "{\"document\": \"Budget\"}", "approved");
    slack.awaitCall("chat.postMessage");
    assertThat(slack.calls("functions.completeSuccess")).isEmpty();

    sender.interaction(
        """
        {"type": "block_actions", "function_data": {"execution_id": "Fx1"},
         "actions": [{"type": "button", "action_id": "approved", "value": "Budget"}]}""");

    var call = slack.awaitCall("functions.completeSuccess");
    assertThat(call.parameter("function_execution_id")).isEqualTo("Fx1");
    assertThat(call.parameter("outputs")).isEqualTo("{\"approved\":\"Budget\"}");
  }
}
