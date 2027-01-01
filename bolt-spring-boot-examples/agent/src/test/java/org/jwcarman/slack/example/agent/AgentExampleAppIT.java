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
package org.jwcarman.slack.example.agent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.nio.file.Path;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.jwcarman.slack.bolt.test.AutoConfigureMockSlack;
import org.jwcarman.slack.bolt.test.MockSlack;
import org.jwcarman.slack.bolt.test.SlackManifest;
import org.jwcarman.slack.bolt.test.SlackSender;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.ApplicationContext;

/** The whole agent, connected to a mock in place of Slack. */
@AutoConfigureMockSlack(manifest = "manifest.json")
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@SpringBootTest(
    webEnvironment = WebEnvironment.NONE,
    properties = {
      "SLACK_APP_TOKEN=xapp-test",
      "SLACK_BOT_TOKEN=xoxb-test",
      "agent.time-per-word=20ms"
    })
class AgentExampleAppIT {

  @Autowired private ApplicationContext context;
  @Autowired private SlackSender sender;
  @Autowired private MockSlack slack;

  @Test
  void the_manifest_matches_the_handlers() {
    assertThat(SlackManifest.read(Path.of("manifest.json")).problems(context)).isEmpty();
  }

  @Test
  void a_question_is_answered_in_a_thread() {
    ask("How are you?", "");

    var answer = slack.awaitCall("chat.postMessage");
    assertThat(answer.parameter("text")).isEqualTo("That was 3 words.");
    assertThat(answer.parameter("channel")).isEqualTo("D1");
    assertThat(answer.parameter("thread_ts")).isEqualTo("1.1");
    awaitStatuses("processing", "active");
  }

  @Test
  void a_follow_up_is_answered_in_the_same_thread() {
    ask("Really?", ", \"thread_ts\": \"0.9\"");

    assertThat(slack.awaitCall("chat.postMessage").parameter("thread_ts")).isEqualTo("0.9");
    awaitStatuses("processing", "active");
  }

  @Test
  void the_answer_knows_what_the_user_is_looking_at() {
    ask(
        "What is this?",
        """
        , "app_context": {"entities": [
            {"type": "slack#/types/channel_id", "value": "C2", "team_id": "T1"}]}""");

    assertThat(slack.awaitCall("chat.postMessage").parameter("text"))
        .isEqualTo("That was 3 words. You are looking at <#C2>.");
    awaitStatuses("processing", "active");
  }

  @Test
  void the_user_may_be_looking_at_nothing() {
    ask("Hello", ", \"app_context\": {}");

    assertThat(slack.awaitCall("chat.postMessage").parameter("text"))
        .isEqualTo("That was 1 words.");
    awaitStatuses("processing", "active");
  }

  @Test
  void the_stop_button_ends_the_work() {
    ask("very ".repeat(10_000), "");

    stop();

    assertThat(slack.awaitCall("chat.postMessage").parameter("text")).isEqualTo("Stopped.");
    awaitStatuses("processing", "active");
    assertThat(slack.calls("chat.postMessage")).hasSize(1);
  }

  @Test
  void stopping_too_late_does_no_harm() {
    stop();

    awaitStatuses("active");
  }

  @Test
  void a_failure_does_not_leave_the_user_waiting() {
    ask(" ", "");

    assertThat(slack.awaitCall("chat.postMessage").parameter("text")).startsWith("Sorry");
    awaitStatuses("processing", "active");
  }

  @Test
  void a_change_of_context_is_acknowledged() {
    var reply =
        sender.event(
            """
            {"type": "app_context_changed", "channel": "D1", "user": "U1", "context": {"entities": [
              {"type": "slack#/types/message_context",
               "value": {"message_ts": "1.1", "channel_id": "C2"}}]}}""");

    assertThat(reply.status()).isEqualTo(200);
  }

  @Test
  void the_change_of_its_own_status_is_acknowledged() {
    var reply =
        sender.event(
            """
            {"type": "message", "subtype": "message_changed", "channel": "D1", "channel_type": "im",
             "hidden": true, "ts": "1.2",
             "message": {"type": "message", "user": "U1", "text": "How are you?", "ts": "1.1",
               "thread_ts": "1.1", "agent_session": {"status": "processing"}}}""");

    assertThat(reply.status()).isEqualTo(200);
  }

  private void ask(String question, String more) {
    sender.event(
        """
        {"type": "message", "channel": "D1", "channel_type": "im", "user": "U1", "ts": "1.1",
         "text": "%s"%s}"""
            .formatted(question, more));
  }

  private void stop() {
    sender.event(
        """
        {"type": "agent_session_stopped", "channel": "D1", "user": "U1", "thread_ts": "1.1",
         "streaming_message_ts": []}""");
  }

  private void awaitStatuses(String... statuses) {
    await()
        .untilAsserted(
            () ->
                assertThat(slack.calls("agents.sessions.setStatus"))
                    .extracting(call -> call.parameter("status"))
                    .containsExactly(statuses));
  }
}
