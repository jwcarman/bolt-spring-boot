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

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.jwcarman.slack.bolt.autoconfigure.SlackAppCustomizer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;

import com.slack.api.app_backend.SlackSignature;

/** The whole application over HTTP and through Bolt, with a fake in place of Slack. */
@ExtendWith(OutputCaptureExtension.class)
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@SpringBootTest(
    webEnvironment = WebEnvironment.RANDOM_PORT,
    properties = {"SLACK_BOT_TOKEN=xoxb-T1", "SLACK_SIGNING_SECRET=" + ExampleAppIT.SIGNING_SECRET})
class ExampleAppIT {

  static final String SIGNING_SECRET = "my-signing-secret";

  /** Sends Bolt's calls to the fake instead of Slack. */
  @TestConfiguration
  static class UseFakeSlack {
    @Bean
    FakeSlack fakeSlack() throws IOException {
      return new FakeSlack();
    }

    @Bean
    SlackAppCustomizer callFakeSlack(FakeSlack slack) {
      return app -> app.config().getSlack().getConfig().setMethodsEndpointUrlPrefix(slack.url());
    }
  }

  @LocalServerPort private int port;
  @Autowired private FakeSlack slack;

  @BeforeEach
  void forget_earlier_calls() {
    slack.forgetCalls();
  }

  @Test
  void hello_greets_the_user() throws Exception {
    var response = command("/hello", "");

    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(response.body()).contains("Hello, James!");
  }

  @Test
  void echo_repeats_the_text() throws Exception {
    assertThat(command("/echo", "good morning").body()).contains(":mega: good morning");
  }

  @Test
  void log_answers_without_a_message(CapturedOutput output) throws Exception {
    var response = command("/log", "for the record");

    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(response.body()).isEmpty();
    assertThat(output).contains("User U1 said: for the record");
  }

  @Test
  void a_mention_is_answered_in_the_channel() throws Exception {
    var response = event("app_mention", "are you there?");

    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(slack.calls())
        .singleElement()
        .satisfies(
            call -> {
              assertThat(call.method()).isEqualTo("chat.postMessage");
              assertThat(call.token()).isEqualTo("xoxb-T1");
              assertThat(call.body())
                  .contains("channel=C1", "You mentioned me! You said: are you there?");
            });
  }

  @Test
  void only_a_message_with_hello_is_answered() throws Exception {
    event("message", "nothing to see here");
    assertThat(slack.calls()).isEmpty();

    event("message", "well, Hello there");
    assertThat(slack.calls())
        .singleElement()
        .extracting(FakeSlack.Call::body)
        .asString()
        .contains("I heard you say: well, Hello there");
  }

  @Test
  void the_shortcut_opens_the_feedback_form() throws Exception {
    interaction(
        """
        {"type": "shortcut", "callback_id": "open-feedback-form", "trigger_id": "trigger-1",
         "team": {"id": "T1"}, "user": {"id": "U1"}}""");

    assertThat(slack.calls())
        .singleElement()
        .satisfies(
            call -> {
              assertThat(call.method()).isEqualTo("views.open");
              assertThat(call.body()).contains("trigger_id=trigger-1", "submit-feedback");
            });
  }

  @Test
  void the_submitted_feedback_reaches_the_handler(CapturedOutput output) throws Exception {
    var response =
        interaction(
            """
            {"type": "view_submission", "team": {"id": "T1"}, "user": {"id": "U1"},
             "view": {"type": "modal", "callback_id": "submit-feedback", "state": {"values": {"feedback": {
               "comments": {"type": "plain_text_input", "value": "Great framework!"}}}}}}""");

    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(output).contains("Feedback from U1: Great framework!");
  }

  @Test
  void a_request_with_another_signature_is_rejected() throws Exception {
    var body = "command=/hello&user_name=James&team_id=T1";

    var response = post("application/x-www-form-urlencoded", body, "another-secret");

    assertThat(response.statusCode()).isEqualTo(401);
  }

  private HttpResponse<String> command(String command, String text) throws Exception {
    return form(
        "command=%s&text=%s&user_id=U1&user_name=James&team_id=T1&channel_id=C1"
            .formatted(encode(command), encode(text)));
  }

  private HttpResponse<String> interaction(String payload) throws Exception {
    return form("payload=" + encode(payload));
  }

  private HttpResponse<String> event(String type, String text) throws Exception {
    return post(
        "application/json",
        """
        {"type": "event_callback", "team_id": "T1", "event": {"type": "%s", "text": "%s",
         "channel": "C1", "user": "U1", "ts": "1.1"}}"""
            .formatted(type, text),
        SIGNING_SECRET);
  }

  private HttpResponse<String> form(String body) throws Exception {
    return post("application/x-www-form-urlencoded", body, SIGNING_SECRET);
  }

  private HttpResponse<String> post(String contentType, String body, String secret)
      throws Exception {
    var timestamp = String.valueOf(Instant.now().getEpochSecond());
    var request =
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/slack/events"))
            .header("Content-Type", contentType)
            .header(SlackSignature.HeaderNames.X_SLACK_REQUEST_TIMESTAMP, timestamp)
            .header(
                SlackSignature.HeaderNames.X_SLACK_SIGNATURE,
                new SlackSignature.Generator(secret).generate(timestamp, body))
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build();
    try (var client = HttpClient.newHttpClient()) {
      return client.send(request, HttpResponse.BodyHandlers.ofString());
    }
  }

  private static String encode(String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8);
  }
}
