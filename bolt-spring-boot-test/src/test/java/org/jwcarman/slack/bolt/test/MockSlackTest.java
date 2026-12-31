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
import static org.awaitility.Awaitility.await;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;

/** Calls the mock over HTTP, in ways the Slack SDK does and does not. */
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class MockSlackTest {

  private MockSlack slack;

  @BeforeEach
  void start() throws Exception {
    slack = new MockSlack();
  }

  @AfterEach
  void close() {
    slack.close();
  }

  @Test
  void a_token_names_its_workspace() throws Exception {
    assertThat(call("auth.test", "xoxb-T42", "text/plain", "")).contains("\"team_id\": \"T42\"");
    assertThat(slack.calls()).isEmpty();
    assertThat(slack.calls("auth.test")).hasSize(1);
  }

  @Test
  void a_token_can_name_an_organization() throws Exception {
    assertThat(call("auth.test", "xoxb-E42", "text/plain", ""))
        .contains("\"enterprise_id\": \"E42\"", "\"is_enterprise_install\": true");
  }

  @Test
  void a_WebSocket_survives_a_message_it_does_not_expect() {
    try (var client = HttpClient.newHttpClient()) {
      var socket =
          client
              .newWebSocketBuilder()
              .buildAsync(URI.create(slack.webSocketUrl()), new WebSocket.Listener() {})
              .join();
      socket.sendText("{\"envelope_id\": \"unknown\"}", true).join();
      await().untilAsserted(() -> assertThat(slack.isConnected()).isTrue());
      socket.abort();
    }
    await().untilAsserted(() -> assertThat(slack.isConnected()).isFalse());
  }

  @Test
  void waits_for_a_call() throws Exception {
    var waiting = CompletableFuture.supplyAsync(() -> slack.awaitCall("api.test"));

    call("chat.update", "xoxb-1", "text/plain", "");
    call("api.test", "xoxb-1", "text/plain", "");

    assertThat(waiting.get(10, TimeUnit.SECONDS).method()).isEqualTo("api.test");
  }

  @Test
  void names_the_other_calls_when_the_one_it_waits_for_does_not_come() throws Exception {
    call("chat.update", "xoxb-1", "text/plain", "");
    var timeout = Duration.ofMillis(1);

    assertThatThrownBy(() -> slack.awaitCall("api.test", timeout))
        .isInstanceOf(AssertionError.class)
        .hasMessageContainingAll("did not call api.test", "chat.update");
  }

  @Test
  void stops_waiting_when_interrupted() {
    Thread.currentThread().interrupt();

    assertThatThrownBy(() -> slack.awaitCall("api.test")).hasMessageContaining("Interrupted");
    assertThat(Thread.interrupted()).isTrue();
  }

  @Test
  void closing_keeps_the_thread_interrupted() {
    Thread.currentThread().interrupt();

    slack.close();

    assertThat(Thread.interrupted()).isTrue();
  }

  @Test
  void a_form_becomes_parameters() throws Exception {
    call("chat.update", "xoxb-1", "application/x-www-form-urlencoded", "text=a%26b&ts=1.1&thread=");

    assertThat(slack.calls())
        .containsExactly(
            new SlackApiCall(
                "chat.update", "xoxb-1", Map.of("text", "a&b", "ts", "1.1", "thread", "")));
  }

  @Test
  void a_JSON_object_becomes_parameters() throws Exception {
    call("chat.update", "xoxb-1", "application/json", "{\"text\": \"hi\", \"blocks\": [1, 2]}");

    assertThat(slack.calls())
        .containsExactly(
            new SlackApiCall("chat.update", "xoxb-1", Map.of("text", "hi", "blocks", "[1,2]")));
  }

  @Test
  void a_body_of_another_type_has_no_parameters() throws Exception {
    assertThat(call("files.upload", "xoxb-1", "multipart/form-data", "--x")).contains("true");
    call("api.test", "xoxb-1", "application/x-www-form-urlencoded", "");

    assertThat(slack.calls()).allSatisfy(call -> assertThat(call.parameters()).isEmpty());
  }

  private String call(String method, String token, String contentType, String body)
      throws Exception {
    var request =
        HttpRequest.newBuilder(URI.create(slack.url() + method))
            .header("Authorization", "Bearer " + token)
            .header("Content-Type", contentType)
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build();
    try (var client = HttpClient.newHttpClient()) {
      return client.send(request, HttpResponse.BodyHandlers.ofString()).body();
    }
  }
}
