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

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import org.java_websocket.WebSocket;
import org.java_websocket.handshake.ClientHandshake;
import org.java_websocket.server.WebSocketServer;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** Slack's side of Socket Mode: the application connects to it, and requests go out from here. */
final class MockSocket extends WebSocketServer implements SlackTransport {

  /** Slack tells the user that the application did not respond after this time. */
  private static final long TIMEOUT_MILLIS = 3_000;

  /** How long to wait for a reply before {@link #waitFor asking again} to write the request. */
  private static final long WRITE_AGAIN_MILLIS = 100;

  /** How long to wait for replies that are still on their way when this stops. */
  private static final Duration LAST_REPLIES = Duration.ofSeconds(1);

  private static final String ENVELOPE_ID = "envelope_id";
  private static final String PAYLOAD = "payload";

  /** Not this object: the server holds that lock while it waits for the thread that calls us. */
  private final Object changed = new Object();

  private final Duration reconnectTimeout;
  private final CompletableFuture<Integer> port = new CompletableFuture<>();
  private final Map<String, CompletableFuture<SlackReply>> replies = new ConcurrentHashMap<>();
  private final AtomicReference<WebSocket> connection = new AtomicReference<>();

  MockSocket() {
    this(Duration.ofSeconds(20));
  }

  MockSocket(Duration reconnectTimeout) {
    super(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 1);
    this.reconnectTimeout = reconnectTimeout;
    setDaemon(true);
    start();
    port.join();
  }

  /** The port it listens on. */
  int port() {
    return port.join();
  }

  /** Whether the application is connected. */
  boolean isConnected() {
    var current = connection.get();
    return current != null && current.isOpen();
  }

  /** Whether the application uses Socket Mode, even if it is reconnecting right now. */
  boolean wasConnected() {
    return connection.get() != null;
  }

  /** Waits for an application that is reconnecting, which Bolt does within about 5 seconds. */
  private WebSocket connected() {
    try {
      if (!await(this::isConnected, reconnectTimeout)) {
        throw new IllegalStateException(
            "The application is no longer connected to MockSlack in Socket Mode");
      }
      return connection.get();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Interrupted while the application was reconnecting", e);
    }
  }

  /**
   * Whether the condition has become true in time. Whatever may change it calls {@link #changed()}.
   */
  private boolean await(BooleanSupplier condition, Duration timeout) throws InterruptedException {
    var deadline = System.nanoTime() + timeout.toNanos();
    synchronized (changed) {
      while (!condition.getAsBoolean()) {
        var remaining = Duration.ofNanos(deadline - System.nanoTime()).toMillis();
        if (remaining <= 0) {
          return false;
        }
        changed.wait(remaining);
      }
      return true;
    }
  }

  private void changed() {
    synchronized (changed) {
      changed.notifyAll();
    }
  }

  /**
   * Stops, but first takes the replies that are still on their way. An application that stops at
   * the same time may just have sent one.
   */
  @Override
  public void stop() throws InterruptedException {
    await(() -> !isConnected() || hasEveryReply(), LAST_REPLIES);
    super.stop();
  }

  private boolean hasEveryReply() {
    return replies.values().stream().allMatch(CompletableFuture::isDone);
  }

  @Override
  public SlackReply send(RequestType type, JsonObject payload) {
    var id = UUID.randomUUID().toString();
    var envelope = new JsonObject();
    envelope.addProperty("type", type.socketModeName());
    envelope.addProperty(ENVELOPE_ID, id);
    envelope.add(PAYLOAD, payload);
    var reply = new CompletableFuture<SlackReply>();
    replies.put(id, reply);
    var application = connected();
    application.send(envelope.toString());
    return waitFor(reply, application);
  }

  /**
   * Waits for the reply. When the server's thread finishes writing something else, such as a pong,
   * just as a request is queued, it stops writing and leaves the request in the queue. So this asks
   * it to write again, which does nothing if the queue is empty.
   */
  private SlackReply waitFor(CompletableFuture<SlackReply> reply, WebSocket application) {
    for (var waited = 0L;
        waited < TIMEOUT_MILLIS && !reply.isDone();
        waited += WRITE_AGAIN_MILLIS) {
      onWriteDemand(application);
      reply
          .copy()
          .completeOnTimeout(SlackReply.NONE, WRITE_AGAIN_MILLIS, TimeUnit.MILLISECONDS)
          .join();
    }
    return reply.getNow(SlackReply.NONE);
  }

  @Override
  public void onStart() {
    port.complete(getPort());
  }

  /** The last connection counts: Bolt opens a new one before it closes the old one. */
  @Override
  public void onOpen(WebSocket opened, ClientHandshake handshake) {
    connection.set(opened);
    opened.send("{\"type\": \"hello\"}");
    changed();
  }

  @Override
  public void onMessage(WebSocket sender, String message) {
    var json = JsonParser.parseString(message).getAsJsonObject();
    var payload = json.get(PAYLOAD);
    var reply = replies.get(json.get(ENVELOPE_ID).getAsString());
    reply.complete(new SlackReply(200, payload == null ? "" : payload.toString()));
    changed();
  }

  @Override
  public void onClose(WebSocket closed, int code, String reason, boolean remote) {
    changed();
  }

  /** Only a server that could not start has no connection to blame. */
  @Override
  public void onError(WebSocket failed, Exception e) {
    port.completeExceptionally(e);
  }
}
