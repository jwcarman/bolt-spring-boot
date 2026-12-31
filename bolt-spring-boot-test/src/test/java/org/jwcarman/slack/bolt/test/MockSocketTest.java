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

import static java.util.concurrent.CompletableFuture.delayedExecutor;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** An application whose connection drops. */
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class MockSocketTest {

  private final HttpClient http = HttpClient.newHttpClient();
  private MockSocket slack = new MockSocket();

  /** Acknowledges every request. */
  private static class Application implements WebSocket.Listener {
    @Override
    public CompletionStage<?> onText(WebSocket socket, CharSequence text, boolean last) {
      var id = JsonParser.parseString(text.toString()).getAsJsonObject().get("envelope_id");
      if (id != null) {
        socket.sendText("{\"envelope_id\": %s}".formatted(id), true);
      }
      socket.request(1);
      return null;
    }
  }

  /** Acknowledges a request when the test says so. */
  private static class SlowApplication extends Application {
    private final CountDownLatch received = new CountDownLatch(1);
    private final CompletableFuture<Void> finish = new CompletableFuture<>();

    @Override
    public CompletionStage<?> onText(WebSocket socket, CharSequence text, boolean last) {
      if (text.toString().contains("envelope_id")) {
        received.countDown();
        finish.thenRun(() -> super.onText(socket, text, last));
        return null;
      }
      return super.onText(socket, text, last);
    }
  }

  @AfterEach
  void close() throws Exception {
    http.close();
    slack.stop();
  }

  private WebSocket connect() {
    return connect(new Application());
  }

  private WebSocket connect(Application application) {
    return http.newWebSocketBuilder()
        .buildAsync(URI.create("ws://localhost:" + slack.port()), application)
        .join();
  }

  private void connectAndDrop() {
    var application = connect();
    await().until(slack::isConnected);
    application.abort();
    await().until(() -> !slack.isConnected());
  }

  private SlackReply send() {
    return slack.send(SlackTransport.RequestType.COMMAND, new JsonObject());
  }

  @Test
  void a_request_waits_until_the_application_has_reconnected() {
    connectAndDrop();

    var reply = CompletableFuture.supplyAsync(this::send);
    assertThat(reply).isNotDone();
    var application = connect();

    assertThat(reply.join()).isEqualTo(new SlackReply(200, ""));
    application.abort();
  }

  @Test
  void a_reply_on_its_way_still_arrives_when_the_mock_stops() throws Exception {
    var application = new SlowApplication();
    var socket = connect(application);
    await().until(slack::isConnected);
    var reply = CompletableFuture.supplyAsync(this::send);
    assertThat(application.received.await(5, TimeUnit.SECONDS)).isTrue();

    application.finish.completeAsync(() -> null, delayedExecutor(200, TimeUnit.MILLISECONDS));
    slack.stop();

    assertThat(reply.join()).isEqualTo(new SlackReply(200, ""));
    socket.abort();
  }

  @Test
  void a_request_fails_when_the_application_does_not_reconnect() throws Exception {
    slack.stop();
    slack = new MockSocket(Duration.ofMillis(50));
    connectAndDrop();

    assertThatThrownBy(this::send).hasMessageContaining("no longer connected");
  }

  @Test
  void a_request_stops_waiting_when_it_is_interrupted() {
    connectAndDrop();
    Thread.currentThread().interrupt();

    assertThatThrownBy(this::send).hasMessageContaining("Interrupted");
    assertThat(Thread.interrupted()).isTrue();
  }
}
