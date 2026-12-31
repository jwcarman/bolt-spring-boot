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

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;

import com.slack.api.bolt.App;
import com.slack.api.bolt.AppConfig;
import com.slack.api.bolt.response.Response;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class SlackSocketConnectionTest {

  private final FakeSocketModeClient slack = new FakeSocketModeClient();
  // Without Bolt's own middleware, which would call Slack
  private final App app = new App(AppConfig.builder().build(), List.of());
  private final SlackSocketConnection connection =
      new SlackSocketConnection(true, app, 1, () -> slack.client);

  private final CountDownLatch handlerStarted = new CountDownLatch(1);
  private final CountDownLatch handlerMayFinish = new CountDownLatch(1);
  private final CompletableFuture<Boolean> interrupted = new CompletableFuture<>();
  private final CompletableFuture<Void> stopped = new CompletableFuture<>();

  @AfterEach
  void stop() {
    connection.destroy();
  }

  private static Thread keepAlive() {
    return Thread.getAllStackTraces().keySet().stream()
        .filter(thread -> "slack-socket-mode".equals(thread.getName()))
        .findFirst()
        .orElse(null);
  }

  /** Starts with a handler that is still running when this returns. */
  private void startWithRunningHandler() throws Exception {
    app.command(
        "/slow",
        (request, context) -> {
          handlerStarted.countDown();
          try {
            handlerMayFinish.await();
            interrupted.complete(false);
          } catch (InterruptedException _) {
            interrupted.complete(true);
          }
          return Response.ok("done");
        });
    connection.start();
    slack.command("1", "/slow");
    assertThat(handlerStarted.await(5, SECONDS)).isTrue();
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
    assertThat(slack.calls).containsExactly("connect", "close");
  }

  @Test
  void can_start_again() {
    connection.start();
    connection.stop();
    connection.start();

    assertThat(connection.isRunning()).isTrue();
  }

  @Test
  void waits_for_a_running_handler_and_its_reply_before_it_disconnects() throws Exception {
    startWithRunningHandler();

    connection.stop(() -> stopped.complete(null));
    assertThat(stopped).isNotDone();
    assertThat(connection.isRunning()).isTrue();
    assertThat(slack.calls).doesNotContain("close");
    handlerMayFinish.countDown();

    stopped.get(5, SECONDS);
    assertThat(interrupted.get(5, SECONDS)).isFalse();
    assertThat(slack.replies).hasSize(1);
    assertThat(slack.calls).containsExactly("connect", "close");
    assertThat(connection.isRunning()).isFalse();
  }

  @Test
  void interrupts_a_handler_that_takes_too_long() throws Exception {
    startWithRunningHandler();

    connection.stop(() -> stopped.complete(null));
    connection.destroy();

    assertThat(interrupted.get(5, SECONDS)).isTrue();
    stopped.get(5, SECONDS);
    assertThat(slack.calls).containsExactly("connect", "close");
  }

  @Test
  void fails_when_slack_refuses_the_token() {
    var cause = new IllegalStateException("invalid_auth");
    var refused =
        new SlackSocketConnection(
            true,
            app,
            1,
            () -> {
              throw cause;
            });

    assertThatThrownBy(refused::start)
        .hasMessage("Could not connect to Slack in Socket Mode")
        .hasCause(cause);
    assertThat(refused.isRunning()).isFalse();
  }

  @Test
  void closes_the_client_when_it_fails_to_connect() {
    slack.connectFailure = new IllegalStateException("no route");

    assertThatThrownBy(connection::start).hasCause(slack.connectFailure);
    assertThat(slack.calls).containsExactly("connect", "close");
    assertThat(connection.isRunning()).isFalse();
  }

  @Test
  void fails_when_the_WebSocket_does_not_open_and_stops_trying() {
    slack.opens = false;

    assertThatThrownBy(connection::start).cause().hasMessageContaining("did not open");
    assertThat(slack.calls).containsExactly("connect", "close");
    assertThat(connection.isRunning()).isFalse();
  }

  @Test
  void stops_when_closing_fails() {
    slack.closeFailure = new IllegalStateException("gone");
    connection.start();

    assertThatCode(connection::stop).doesNotThrowAnyException();
    assertThat(connection.isRunning()).isFalse();
  }

  @Test
  void never_connects_when_disabled() {
    var disabled = new SlackSocketConnection(false, app, 1, () -> slack.client);

    disabled.start();

    assertThat(disabled.isAutoStartup()).isFalse();
    assertThat(disabled.isRunning()).isFalse();
    assertThat(slack.calls).isEmpty();
    assertThat(connection.isAutoStartup()).isTrue();
  }
}
