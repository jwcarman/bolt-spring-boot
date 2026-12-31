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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;

import com.slack.api.bolt.App;
import com.slack.api.bolt.AppConfig;
import com.slack.api.bolt.jakarta_socket_mode.SocketModeApp;
import com.slack.api.socket_mode.SocketModeClient;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class SlackSocketConnectionTest {

  private final List<String> calls = new ArrayList<>();
  private final FakeSocket socket = new FakeSocket();
  private final SlackSocketConnection connection = new SlackSocketConnection(true, () -> socket);

  /** Bolt's side of a connection that opens unless a test says otherwise. */
  private class FakeSocket extends SocketModeApp {
    private Exception startFailure;
    private boolean opens = true;
    private IOException closeFailure;
    private boolean hasClient = true;

    FakeSocket() {
      super(() -> null, new App(AppConfig.builder().build(), List.of()));
    }

    @Override
    public void startAsync() throws Exception {
      if (startFailure != null) {
        throw startFailure;
      }
    }

    @Override
    public void close() {
      calls.add("close app");
    }

    @Override
    public SocketModeClient getClient() {
      return hasClient ? client() : null;
    }

    private SocketModeClient client() {
      return (SocketModeClient)
          Proxy.newProxyInstance(
              getClass().getClassLoader(),
              new Class<?>[] {SocketModeClient.class},
              (proxy, method, arguments) -> {
                if ("verifyConnection".equals(method.getName())) {
                  return opens;
                }
                calls.add(method.getName() + " client");
                if (closeFailure != null) {
                  throw closeFailure;
                }
                return null;
              });
    }
  }

  @AfterEach
  void stop() {
    if (connection.isRunning()) {
      connection.stop();
    }
  }

  private static Thread keepAlive() {
    return Thread.getAllStackTraces().keySet().stream()
        .filter(thread -> "slack-socket-mode".equals(thread.getName()))
        .findFirst()
        .orElse(null);
  }

  @Test
  void keeps_the_application_running_until_it_stops() throws Exception {
    connection.start();

    var thread = keepAlive();
    assertThat(connection.isRunning()).isTrue();
    assertThat(thread).isNotNull();
    assertThat(thread.isDaemon()).isFalse();

    connection.stop();

    thread.join(5_000);
    assertThat(thread.isAlive()).isFalse();
    assertThat(connection.isRunning()).isFalse();
  }

  @Test
  void closes_the_client_after_the_app() {
    connection.start();
    connection.stop();

    assertThat(calls).containsExactly("close app", "close client");
  }

  @Test
  void can_start_again() {
    connection.start();
    connection.stop();
    connection.start();

    assertThat(connection.isRunning()).isTrue();
  }

  @Test
  void fails_when_bolt_does() {
    var cause = new IllegalStateException("invalid_auth");
    socket.startFailure = cause;
    socket.hasClient = false;

    assertThatThrownBy(connection::start)
        .hasMessage("Could not connect to Slack in Socket Mode")
        .hasCause(cause);
    assertThat(calls).containsExactly("close app");
    assertThat(connection.isRunning()).isFalse();
  }

  @Test
  void fails_when_the_WebSocket_does_not_open_and_stops_trying() {
    socket.opens = false;

    assertThatThrownBy(connection::start).cause().hasMessageContaining("did not open");
    assertThat(calls).containsExactly("close app", "close client");
    assertThat(connection.isRunning()).isFalse();
  }

  @Test
  void stops_when_closing_fails() {
    socket.closeFailure = new IOException("gone");
    connection.start();

    assertThatCode(connection::stop).doesNotThrowAnyException();
    assertThat(connection.isRunning()).isFalse();
  }

  @Test
  void starts_with_the_context_only_when_enabled() {
    assertThat(connection.isAutoStartup()).isTrue();
    assertThat(new SlackSocketConnection(false, () -> socket).isAutoStartup()).isFalse();
  }
}
