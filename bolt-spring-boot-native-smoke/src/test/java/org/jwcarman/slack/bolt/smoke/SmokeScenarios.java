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
package org.jwcarman.slack.bolt.smoke;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.jwcarman.slack.bolt.test.MockSlack;
import org.jwcarman.slack.bolt.test.SlackApiCall;
import org.jwcarman.slack.bolt.test.SlackSender;
import org.springframework.beans.factory.annotation.Autowired;

/** What {@link SmokeApp} must do, wherever it runs. It starts without an installation. */
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
abstract class SmokeScenarios {

  private static final Pattern STATE = Pattern.compile("state=([^&\"]+)");

  @Autowired protected MockSlack slack;
  @Autowired private SlackSender sender;

  /** Where the application listens. */
  protected abstract int port();

  /** Where the application finds the mock, with a slash at the end. */
  protected abstract String slackUrl();

  @BeforeEach
  void install_the_app_for_an_organization() throws Exception {
    slack.answer(
        "oauth.v2.access",
        """
        {"ok": true, "app_id": "A1", "token_type": "bot", "access_token": "xoxb-E1",
         "scope": "commands,chat:write", "bot_user_id": "UBOT", "authed_user": {"id": "U1"},
         "team": null, "enterprise": {"id": "E1", "name": "Acme"}, "is_enterprise_install": true}""");

    var page = get("/slack/install", "");
    var state = STATE.matcher(page.body());
    assertThat(state.find()).isTrue();
    var cookie = page.headers().firstValue("Set-Cookie").orElseThrow().split(";")[0];
    var done = get("/slack/oauth_redirect?code=any&state=" + state.group(1), cookie);

    assertThat(done.statusCode()).isEqualTo(200);
    assertThat(slack.calls("oauth.v2.access")).hasSize(1);
  }

  @Test
  void a_command() {
    assertThat(workspace().command("/where").body()).contains("You are in T7");
  }

  @Test
  void a_button_with_a_response() {
    click("respond", "tea");

    assertThat(slack.calls(MockSlack.RESPONSE_URL))
        .extracting(call -> call.parameter("text"))
        .containsExactly("You chose tea");
  }

  @Test
  void a_button_whose_id_matches_a_pattern() {
    click("approve-42", "tea");

    assertThat(slack.calls(MockSlack.RESPONSE_URL))
        .extracting(call -> call.parameter("text"))
        .containsExactly("Approved tea");
  }

  @Test
  void a_returned_object() {
    assertThat(workspace().clickButton("status", "x").body())
        .isEqualTo("{\"state\":\"fine\",\"detail\":{\"open\":7}}");
  }

  @Test
  void a_shortcut_that_opens_a_modal() {
    slack.answer(
        "views.open",
        """
        {"ok": true, "view": {"id": "V1", "type": "modal", "blocks": [
          {"type": "input", "block_id": "ticket",
           "element": {"type": "plain_text_input", "action_id": "title"}}]}}""");

    workspace().globalShortcut("new-ticket");

    assertThat(slack.calls("views.open"))
        .singleElement()
        .extracting(call -> call.parameter("view"))
        .asString()
        .contains("\"callback_id\":\"ticket\"", "\"action_id\":\"title\"");
    assertSaid("Opened V1");
  }

  @Test
  void a_shortcut_on_a_message() {
    workspace().messageShortcut("quote", "hello");

    assertSaid("Quoted in T7");
  }

  @Test
  void a_modal_bound_to_a_record() {
    workspace()
        .submitView(
            "ticket",
            """
            {"title": {"x1": {"type": "plain_text_input", "value": "Coffee"}},
             "priority-block": {
               "x2": {"type": "static_select", "selected_option": {"value": "HIGH"}}},
             "b3": {"due-date": {"type": "datepicker", "selected_date": "2026-12-31"}},
             "hours": {"from": {"type": "timepicker", "selected_time": "08:00"},
                       "to": {"type": "timepicker", "selected_time": "17:30"}}}""");

    assertSaid("Coffee is HIGH, due 2026-12-31 from 08:00 to 17:30");
  }

  @Test
  void a_modal_bound_to_parameters() {
    workspace()
        .submitView(
            "rename",
            """
            {"title": {"x1": {"type": "plain_text_input", "value": "Coffee"}},
             "priority": {
               "x2": {"type": "static_select", "selected_option": {"value": "LOW"}}}}""");

    assertSaid("Renamed to Coffee with priority LOW");
  }

  @Test
  void a_workflow_function() {
    workspace()
        .runFunction(
            "place-order", "{\"item\": \"tea\", \"priority\": \"HIGH\"}", "order_id", "priority");

    // Slack only names the organization for a workflow step
    assertThat(slack.awaitCall("functions.completeSuccess").parameter("outputs"))
        .isEqualTo("{\"order_id\":\"E1-tea\",\"priority\":\"HIGH\"}");
  }

  @Test
  void a_workflow_function_without_outputs() {
    workspace().runFunction("note-order", "{\"item\": \"tea\", \"priority\": \"HIGH\"}");

    assertThat(slack.awaitCall("functions.completeSuccess").parameter("outputs")).isEqualTo("{}");
    assertSaid("Noted tea with priority HIGH");
  }

  @Test
  void a_workflow_function_that_completes_later() {
    workspace().runFunction("ask-first", "{\"item\": \"tea\"}", "allowed_by");

    assertThat(slack.awaitCall("chat.postMessage").parameter("text")).isEqualTo("May I order tea?");
    assertThat(slack.calls("functions.completeSuccess")).isEmpty();

    workspace()
        .interaction(
            """
            {"type": "block_actions", "channel": {"id": "C1"},
             "function_data": {"execution_id": "Fx1", "function": {"callback_id": "ask-first"}},
             "actions": [{"type": "button", "action_id": "allow", "value": "tea"}]}""");

    assertThat(slack.calls("functions.completeSuccess"))
        .singleElement()
        .satisfies(
            call -> {
              assertThat(call.parameter("function_execution_id")).isEqualTo("Fx1");
              assertThat(call.parameter("outputs")).isEqualTo("{\"allowed_by\":\"U1\"}");
            });
  }

  @Test
  void a_message() {
    workspace().message("ping pong");

    assertSaid("Heard ping pong");
  }

  @Test
  void a_mention() {
    workspace().mention("hello");

    assertSaid("Mentioned in T7");
  }

  @Test
  void an_event_as_a_parameter() {
    workspace()
        .event(
            """
            {"type": "reaction_added", "user": "U1", "reaction": "tada",
             "item": {"type": "message", "channel": "C9", "ts": "1.2"}}""");

    assertSaid("tada in C9");
  }

  @Test
  void uninstalling_the_app_deletes_its_token() {
    workspace().event("{\"type\": \"app_uninstalled\"}");

    // Bolt answers first and deletes in the background
    await()
        .untilAsserted(
            () -> {
              slack.reset();
              click("respond", "tea");
              assertThat(slack.calls(MockSlack.RESPONSE_URL))
                  .singleElement()
                  .extracting(call -> call.parameter("text"))
                  .asString()
                  .contains("install");
            });
  }

  private SlackSender workspace() {
    return sender.inEnterprise("E1").inTeam("T7");
  }

  /** Clicks a button, with a response URL that the application can reach. */
  private void click(String action, String value) {
    workspace()
        .interaction(
            """
            {"type": "block_actions", "response_url": "%s", "channel": {"id": "C1"},
             "actions": [{"type": "button", "action_id": "%s", "value": "%s"}]}"""
                .formatted(slackUrl() + MockSlack.RESPONSE_URL, action, value));
  }

  private void assertSaid(String text) {
    assertThat(slack.calls("chat.postMessage"))
        .extracting((SlackApiCall call) -> call.parameter("text"))
        .containsExactly(text);
  }

  private HttpResponse<String> get(String path, String cookie)
      throws IOException, InterruptedException {
    var request =
        HttpRequest.newBuilder(URI.create("http://localhost:" + port() + path))
            .header("Cookie", cookie)
            .build();
    try (var client = HttpClient.newHttpClient()) {
      return client.send(request, HttpResponse.BodyHandlers.ofString());
    }
  }
}
