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

import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;

import com.slack.api.bolt.jakarta_socket_mode.SocketModeApp;

/**
 * Keeps the application connected to Slack in Socket Mode while its context runs. It connects last,
 * when every handler is registered, and disconnects first.
 */
final class SlackSocketConnection implements SmartLifecycle {

  private static final Logger log = LoggerFactory.getLogger(SlackSocketConnection.class);

  private final boolean enabled;
  private final Callable<SocketModeApp> factory;
  private SocketModeApp socket;
  private CompletableFuture<Void> stopped;

  /**
   * Creates the connection without opening it.
   *
   * @param enabled whether to connect when the context starts
   * @param factory creates Bolt's side of the connection, once for each start
   */
  SlackSocketConnection(boolean enabled, Callable<SocketModeApp> factory) {
    this.enabled = enabled;
    this.factory = factory;
  }

  @Override
  public boolean isAutoStartup() {
    return enabled;
  }

  /**
   * Connects to Slack.
   *
   * @throws IllegalStateException if that fails. Bolt itself only logs it when the WebSocket does
   *     not open.
   */
  @Override
  public synchronized void start() {
    try {
      socket = open(factory.call());
    } catch (Exception e) {
      throw new IllegalStateException("Could not connect to Slack in Socket Mode", e);
    }
    stopped = new CompletableFuture<>();
    // Without a web server, Bolt's daemon threads alone would let the application exit
    Thread.ofPlatform().name("slack-socket-mode").daemon(false).start(stopped::join);
    log.info("Connected to Slack in Socket Mode");
  }

  @Override
  public synchronized void stop() {
    close(socket);
    socket = null;
    stopped.complete(null);
  }

  @Override
  public synchronized boolean isRunning() {
    return socket != null;
  }

  private static SocketModeApp open(SocketModeApp socket) throws Exception {
    try {
      socket.startAsync();
      if (!socket.getClient().verifyConnection()) {
        throw new IllegalStateException("The WebSocket did not open. Bolt has logged the cause.");
      }
      return socket;
    } catch (Exception e) {
      close(socket);
      throw e;
    }
  }

  /** Closes the client too, which otherwise keeps trying to reconnect. */
  private static void close(SocketModeApp socket) {
    try {
      var client = socket.getClient();
      socket.close();
      if (client != null) {
        client.close();
      }
    } catch (Exception e) {
      log.warn("Could not close the connection to Slack", e);
    }
  }
}
