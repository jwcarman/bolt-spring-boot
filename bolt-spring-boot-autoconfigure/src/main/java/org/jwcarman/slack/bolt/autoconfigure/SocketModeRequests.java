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

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Phaser;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.slack.api.bolt.App;
import com.slack.api.bolt.jakarta_socket_mode.request.SocketModeRequest;
import com.slack.api.bolt.jakarta_socket_mode.request.SocketModeRequestParser;
import com.slack.api.bolt.response.Response;
import com.slack.api.socket_mode.SocketModeClient;

/**
 * Runs the {@link App} for the requests that arrive through a WebSocket, and replies. Bolt's {@code
 * SocketModeApp} does the same, but interrupts the handlers that are running when it closes.
 */
final class SocketModeRequests implements AutoCloseable {

  private static final Logger log = LoggerFactory.getLogger(SocketModeRequests.class);

  private final App app;
  private final SocketModeRequestParser parser;
  private final ExecutorService executor;

  /** Has one party for each unfinished request, and one that leaves to wait for the others. */
  private final Phaser unfinished = new Phaser(1);

  /**
   * Creates the threads that run the handlers.
   *
   * @param app the application that handles the requests
   * @param concurrency how many requests it handles at the same time. Others wait.
   */
  SocketModeRequests(App app, int concurrency) {
    this.app = app;
    this.parser = new SocketModeRequestParser(app.config());
    this.executor =
        Executors.newFixedThreadPool(
            concurrency, Thread.ofPlatform().daemon().name("slack-request-", 1).factory());
  }

  /** Handles a message in the background. Slack also sends some that are not requests. */
  void accept(String message, SocketModeClient client) {
    unfinished.register();
    executor.execute(
        () -> {
          try {
            var request = parser.parse(message);
            if (request != null) {
              handle(request, client);
            }
          } catch (Exception e) {
            log.error("Failed to handle a request from Slack", e);
          } finally {
            unfinished.arriveAndDeregister();
          }
        });
  }

  /** Slack takes a request without a reply as failed, just as it does an HTTP error. */
  private void handle(SocketModeRequest request, SocketModeClient client) throws Exception {
    var response = app.run(request.getBoltRequest());
    if (response.getStatusCode() != 200) {
      log.warn(
          "Slack's request failed (status: {}, body: {})",
          response.getStatusCode(),
          response.getBody());
      return;
    }
    var reply = new JsonObject();
    reply.addProperty("envelope_id", request.getEnvelope().getEnvelopeId());
    if (response.getBody() != null) {
      reply.add("payload", payload(response));
    }
    client.sendSocketModeResponse(reply.toString());
  }

  private static JsonElement payload(Response response) {
    if (response.getContentType().startsWith("application/json")) {
      return JsonParser.parseString(response.getBody());
    }
    var payload = new JsonObject();
    payload.add("text", new JsonPrimitive(response.getBody()));
    return payload;
  }

  /** Waits until no request is unfinished, including those that arrive in the meantime. */
  void awaitFinished() {
    unfinished.awaitAdvance(unfinished.arriveAndDeregister());
  }

  /** Interrupts the handlers that are still running, and stops waiting for them. */
  @Override
  public void close() {
    executor.shutdownNow();
    unfinished.forceTermination();
  }
}
