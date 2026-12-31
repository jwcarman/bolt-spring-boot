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

import java.io.IOException;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.context.SmartLifecycle;

import com.slack.api.bolt.App;
import com.slack.api.socket_mode.SocketModeClient;

/**
 * Connects to Slack in Socket Mode once everything else has started. Before anything else stops, it
 * waits for the running handlers and disconnects.
 */
final class SlackSocketConnection implements SmartLifecycle, DisposableBean {

  private static final Logger log = LoggerFactory.getLogger(SlackSocketConnection.class);

  private final boolean enabled;
  private final App app;
  private final int concurrency;
  private final Callable<SocketModeClient> clientFactory;
  private Connection current;

  /** An open connection, until {@code closed} completes. */
  private record Connection(
      SocketModeClient client, SocketModeRequests requests, CompletableFuture<Void> closed) {}

  /**
   * Creates the connection without opening it.
   *
   * @param enabled whether to connect at all
   * @param app the application that handles the requests
   * @param concurrency how many requests it handles at the same time
   * @param clientFactory creates Slack's client, once for each start
   */
  SlackSocketConnection(
      boolean enabled, App app, int concurrency, Callable<SocketModeClient> clientFactory) {
    this.enabled = enabled;
    this.app = app;
    this.concurrency = concurrency;
    this.clientFactory = clientFactory;
  }

  @Override
  public boolean isAutoStartup() {
    return enabled;
  }

  /**
   * Connects to Slack. Over HTTP this does nothing: {@code ApplicationContext.start()} calls it
   * whatever {@link #isAutoStartup()} says.
   *
   * @throws IllegalStateException if that fails. Slack's client itself only logs it when the
   *     WebSocket does not open.
   */
  @Override
  public synchronized void start() {
    if (!enabled) {
      return;
    }
    try {
      current = open(clientFactory.call());
    } catch (Exception e) {
      throw new IllegalStateException("Could not connect to Slack in Socket Mode", e);
    }
    // Without a web server, the daemon threads alone would let the application exit
    Thread.ofPlatform().name("slack-socket-mode").daemon(false).start(current.closed()::join);
    log.info("Connected to Slack in Socket Mode");
  }

  private Connection open(SocketModeClient client) throws IOException {
    var requests = new SocketModeRequests(app, concurrency);
    var connection = new Connection(client, requests, new CompletableFuture<>());
    try {
      client.addWebSocketMessageListener(message -> requests.accept(message, client));
      app.start();
      client.connect();
      if (!client.verifyConnection()) {
        throw new IllegalStateException("The WebSocket did not open. Slack's client logged why.");
      }
      return connection;
    } catch (IOException | RuntimeException e) {
      close(connection);
      throw e;
    }
  }

  /**
   * Disconnects once the running handlers have replied. Spring waits for that as long as {@code
   * spring.lifecycle.timeout-per-shutdown-phase} says.
   */
  @Override
  public synchronized void stop(Runnable callback) {
    var connection = current;
    Thread.ofPlatform()
        .name("slack-socket-mode-stop")
        .daemon()
        .start(
            () -> {
              connection.requests().awaitFinished();
              stop(connection);
              callback.run();
            });
  }

  /** Disconnects at once. */
  @Override
  public synchronized void stop() {
    stop(current);
  }

  /** Disconnects from handlers that took too long. */
  @Override
  public void destroy() {
    stop();
  }

  @Override
  public synchronized boolean isRunning() {
    return current != null;
  }

  private synchronized void stop(Connection connection) {
    if (connection != null && connection == current) {
      current = null;
      close(connection);
    }
  }

  private void close(Connection connection) {
    try {
      connection.client().close();
    } catch (Exception e) {
      log.warn("Could not close the connection to Slack", e);
    }
    connection.requests().close();
    app.stop();
    connection.closed().complete(null);
  }
}
