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
package org.jwcarman.slack.example;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.jwcarman.slack.bolt.test.AutoConfigureMockSlack;
import org.jwcarman.slack.bolt.test.MockSlack;
import org.jwcarman.slack.bolt.test.SlackManifest;
import org.jwcarman.slack.bolt.test.SlackSender;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationContext;

/** The whole application over HTTP and through Bolt, with a mock in place of Slack. */
@AutoConfigureMockSlack(manifest = "manifest.json")
@ExtendWith(OutputCaptureExtension.class)
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@SpringBootTest(
    webEnvironment = WebEnvironment.RANDOM_PORT,
    properties = {"SLACK_BOT_TOKEN=xoxb-test", "SLACK_SIGNING_SECRET=my-signing-secret"})
class ExampleAppIT {

  @Autowired private ApplicationContext context;
  @Autowired private SlackSender sender;
  @Autowired private MockSlack slack;

  @Test
  void the_manifest_matches_the_handlers() {
    assertThat(SlackManifest.read(Path.of("manifest.json")).problems(context)).isEmpty();
  }

  @Test
  void hello_greets_the_user() {
    var reply = sender.command("/hello");

    assertThat(reply.status()).isEqualTo(200);
    assertThat(reply.body()).contains("Hello, <@U1>!");
  }

  @Test
  void echo_repeats_the_text() {
    assertThat(sender.command("/echo", "good morning").body()).contains(":mega: good morning");
  }

  @Test
  void log_answers_without_a_message(CapturedOutput output) {
    var reply = sender.command("/log", "for the record");

    assertThat(reply.status()).isEqualTo(200);
    assertThat(reply.body()).isEmpty();
    assertThat(output).contains("User U1 said: for the record");
  }

  @Test
  void a_mention_is_answered_in_the_channel() {
    sender.mention("are you there?");

    assertThat(slack.calls("chat.postMessage"))
        .singleElement()
        .satisfies(
            call -> {
              assertThat(call.parameter("channel")).isEqualTo("C1");
              assertThat(call.parameter("text"))
                  .isEqualTo("You mentioned me! You said: are you there?");
            });
  }

  @Test
  void only_a_message_with_hello_is_answered() {
    sender.message("nothing to see here");
    assertThat(slack.calls()).isEmpty();

    sender.message("well, Hello there");
    assertThat(slack.calls("chat.postMessage"))
        .singleElement()
        .extracting(call -> call.parameter("text"))
        .asString()
        .contains("I heard you say: well, Hello there");
  }

  @Test
  void the_shortcut_opens_the_feedback_form() {
    sender.globalShortcut("open-feedback-form");

    assertThat(slack.calls("views.open"))
        .singleElement()
        .satisfies(
            call -> {
              assertThat(call.parameter("trigger_id")).isEqualTo(SlackSender.TRIGGER_ID);
              assertThat(call.parameter("view")).contains("submit-feedback");
            });
  }

  @Test
  void the_submitted_feedback_reaches_the_handler(CapturedOutput output) {
    var reply =
        sender.submitView(
            "submit-feedback",
            """
            {"rating": {"x1": {"type": "static_select", "selected_option": {"value": "3"}}},
             "comments": {"x2": {"type": "plain_text_input", "value": "Great framework!"}}}""");

    assertThat(reply.status()).isEqualTo(200);
    assertThat(output).contains("Feedback from U1: 3 (Great framework!)");
  }
}
