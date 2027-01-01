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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.function.Function;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import com.google.gson.JsonParser;
import com.slack.api.bolt.App;
import com.slack.api.bolt.AppConfig;

/** What is sent, in full. Here a {@link MockSlack} receives it, in place of an application. */
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class SlackSenderTest {

  private static final String SENDER =
      """
      "user": {"id": "U1", "name": "user", "username": "user"}, "team": {"id": "T1"},
      "trigger_id": "trigger-1", "response_url": "http://reply"
      """;

  private MockSlack receiver;
  private SlackSender sender;

  @BeforeEach
  void start() throws Exception {
    receiver = new MockSlack();
    var environment = new MockEnvironment();
    environment.setProperty("local.server.port", receiver.url().replaceAll("\\D", ""));
    var app = new App(AppConfig.builder().signingSecret("secret").build(), new ArrayList<>());
    sender = new SlackSender(new SlackEndpoint(app, "/events", environment), "http://reply");
  }

  @AfterEach
  void close() {
    receiver.close();
  }

  @Test
  void a_button_click() {
    assertInteraction(
        s -> s.clickButton("vote", "yes"),
        """
        {%s, "type": "block_actions", "channel": {"id": "C1"},
         "actions": [{"type": "button", "action_id": "vote", "value": "yes"}]}""");
  }

  @Test
  void a_global_shortcut() {
    assertInteraction(
        s -> s.globalShortcut("open"),
        """
        {%s, "type": "shortcut", "callback_id": "open"}""");
  }

  @Test
  void a_message_shortcut() {
    assertInteraction(
        s -> s.messageShortcut("save", "hi"),
        """
        {%s, "type": "message_action", "callback_id": "save", "channel": {"id": "C1"},
         "message": {"type": "message", "text": "hi", "channel": "C1", "user": "U1",
                     "ts": "1700000000.000100"}}""");
  }

  @Test
  void a_submitted_modal() {
    assertInteraction(
        s -> s.submitView("form", "{\"block\": {}}"),
        """
        {%s, "type": "view_submission",
         "view": {"type": "modal", "callback_id": "form", "state": {"values": {"block": {}}}}}""");
  }

  @Test
  void a_text_input_shares_its_block_with_nothing() {
    var values =
        """
        {"ticket": {"title": {"type": "plain_text_input", "value": "Printer"},
                    "priority": {"type": "static_select", "selected_option": {"value": "2"}}}}""";

    assertThatThrownBy(() -> sender.submitView("form", values))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("block 'ticket' has several inputs, but a plain_text_input");
  }

  @Test
  void an_actions_block_can_have_several_inputs() {
    var values =
        """
        {"when": {"day": {"type": "datepicker", "selected_date": "2026-12-31"},
                  "time": {"type": "timepicker", "selected_time": "20:00"}}}""";

    assertThat(sender.submitView("form", values).status()).isEqualTo(200);
  }

  @Test
  void any_interaction_keeps_what_it_has() {
    assertThat(sender.interaction("{\"type\": \"x\", \"trigger_id\": \"mine\"}").status())
        .isEqualTo(200);

    assertThat(receiver.calls().getFirst().parameter("payload"))
        .contains("\"trigger_id\":\"mine\"")
        .doesNotContain("trigger-1");
  }

  @Test
  void a_mention_in_its_envelope() {
    assertThat(sender.mention("hi").status()).isEqualTo(200);

    var event = receiver.calls().getFirst();
    assertThat(event.parameter("type")).isEqualTo("event_callback");
    assertThat(event.parameter("team_id")).isEqualTo("T1");
    assertThat(event.parameter("api_app_id")).isEqualTo("A1");
    assertThat(JsonParser.parseString(event.parameter("event")))
        .isEqualTo(
            JsonParser.parseString(
                """
                {"type": "app_mention", "text": "hi", "channel": "C1", "user": "U1",
                 "ts": "1700000000.000100"}"""));
  }

  @Test
  void any_event() {
    assertThat(sender.event("{\"type\": \"app_uninstalled\"}").status()).isEqualTo(200);

    assertThat(receiver.calls().getFirst().parameter("event"))
        .isEqualTo("{\"type\":\"app_uninstalled\"}");
  }

  @Test
  void a_command_in_an_organization() {
    assertThat(sender.inEnterprise("E1").command("/hello").status()).isEqualTo(200);

    var form = receiver.calls().getFirst();
    assertThat(form.parameter("team_id")).isEqualTo("T1");
    assertThat(form.parameter("enterprise_id")).isEqualTo("E1");
    assertThat(form.parameter("is_enterprise_install")).isEqualTo("true");
  }

  @Test
  void an_interaction_in_an_organization_has_no_team() {
    assertThat(sender.inEnterprise("E1").globalShortcut("open").status()).isEqualTo(200);

    assertThat(JsonParser.parseString(receiver.calls().getFirst().parameter("payload")))
        .isEqualTo(
            JsonParser.parseString(
                """
                {"user": {"id": "U1", "name": "user", "username": "user", "team_id": "T1"},
                 "team": null, "enterprise": {"id": "E1"}, "is_enterprise_install": true,
                 "trigger_id": "trigger-1", "response_url": "http://reply",
                 "type": "shortcut", "callback_id": "open"}"""));
  }

  @Test
  void an_event_in_an_organization_is_authorized_without_a_team() {
    assertThat(sender.inEnterprise("E1").mention("hi").status()).isEqualTo(200);

    var event = receiver.calls().getFirst();
    assertThat(event.parameter("team_id")).isEqualTo("T1");
    assertThat(event.parameter("enterprise_id")).isEqualTo("E1");
    assertThat(JsonParser.parseString(event.parameter("authorizations")))
        .isEqualTo(
            JsonParser.parseString(
                """
                [{"enterprise_id": "E1", "team_id": null, "user_id": "UBOT", "is_bot": true,
                  "is_enterprise_install": true}]"""));
  }

  @Test
  void uninstalling_from_an_organization_names_only_the_organization() {
    sender.inEnterprise("E1").event("{\"type\": \"app_uninstalled\"}");

    var event = receiver.calls().getFirst();
    assertThat(event.parameter("enterprise_id")).isEqualTo("E1");
    assertThat(event.parameter("team_id")).isNull();
    assertThat(event.parameter("authorizations")).isNull();
  }

  @Test
  void revoked_tokens_of_an_organization_have_it_in_place_of_the_team() {
    sender.inEnterprise("E1").event("{\"type\": \"tokens_revoked\", \"tokens\": {}}");

    var event = receiver.calls().getFirst();
    assertThat(event.parameter("team_id")).isEqualTo("E1");
    assertThat(event.parameter("enterprise_id")).isNull();
  }

  @Test
  void a_workflow_step_of_an_organization_has_it_in_place_of_the_team() {
    sender.inEnterprise("E1").runFunction("create-ticket", "{}");

    var event = receiver.calls().getFirst();
    assertThat(event.parameter("team_id")).isEqualTo("E1");
    assertThat(event.parameter("enterprise_id")).isNull();
    assertThat(event.parameter("authorizations")).isNull();
  }

  private void assertInteraction(Function<SlackSender, SlackReply> send, String expected) {
    assertThat(send.apply(sender).status()).isEqualTo(200);

    assertThat(receiver.calls())
        .singleElement()
        .satisfies(
            call ->
                assertThat(JsonParser.parseString(call.parameter("payload")))
                    .isEqualTo(JsonParser.parseString(expected.formatted(SENDER))));
  }
}
