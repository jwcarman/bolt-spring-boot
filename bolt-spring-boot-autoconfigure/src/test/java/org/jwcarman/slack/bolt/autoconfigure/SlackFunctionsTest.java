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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(10)
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class SlackFunctionsTest {

  private final SlackFunctions functions = new SlackFunctions();
  private final CountDownLatch finish = new CountDownLatch(1);

  @AfterEach
  void destroy() {
    functions.destroy();
  }

  @Test
  void stopping_waits_for_the_running_functions() throws Exception {
    functions.start();
    assertThat(functions.isRunning()).isTrue();
    var finished = new CompletableFuture<Boolean>();
    functions.run(
        () -> {
          await(finish);
          finished.complete(true);
        });

    var stopped = new CompletableFuture<Boolean>();
    functions.stop(() -> stopped.complete(finished.isDone()));

    assertThat(functions.isRunning()).isFalse();
    assertThat(stopped).isNotDone();
    finish.countDown();
    assertThat(stopped.get(5, TimeUnit.SECONDS)).isTrue();
  }

  @Test
  void stopping_again_after_a_restart_still_waits() throws Exception {
    functions.run(() -> await(finish));
    var first = new CompletableFuture<Boolean>();
    functions.stop(() -> first.complete(true));
    functions.start();

    var second = new CompletableFuture<Boolean>();
    functions.stop(() -> second.complete(true));

    assertThatThrownBy(() -> second.get(200, TimeUnit.MILLISECONDS))
        .isInstanceOf(TimeoutException.class);
    finish.countDown();
    assertThat(first.get(5, TimeUnit.SECONDS)).isTrue();
    assertThat(second.get(5, TimeUnit.SECONDS)).isTrue();
  }

  @Test
  void stopping_does_not_wait_when_nothing_runs() throws Exception {
    for (int i = 0; i < 2; i++) {
      var stopped = new CompletableFuture<Boolean>();
      functions.stop(() -> stopped.complete(true));
      assertThat(stopped.get(5, TimeUnit.SECONDS)).isTrue();
    }
  }

  @Test
  void a_function_that_throws_counts_as_finished() throws Exception {
    functions.run(
        () -> {
          throw new IllegalStateException("expected by the test");
        });

    var stopped = new CompletableFuture<Boolean>();
    functions.stop(() -> stopped.complete(true));

    assertThat(stopped.get(5, TimeUnit.SECONDS)).isTrue();
  }

  @Test
  void runs_functions_again_after_a_restart() throws Exception {
    functions.start();
    functions.stop();
    assertThat(functions.isRunning()).isFalse();
    functions.start();

    functions.run(finish::countDown);

    assertThat(finish.await(5, TimeUnit.SECONDS)).isTrue();
  }

  @Test
  void destroying_interrupts_what_still_runs() throws Exception {
    var interrupted = new CompletableFuture<Boolean>();
    var started = new CountDownLatch(1);
    functions.run(
        () -> {
          started.countDown();
          await(finish);
          interrupted.complete(Thread.currentThread().isInterrupted());
        });
    await(started);

    functions.destroy();

    assertThat(interrupted.get(5, TimeUnit.SECONDS)).isTrue();
    Runnable late = finish::countDown;
    assertThatThrownBy(() -> functions.run(late)).isInstanceOf(RejectedExecutionException.class);
  }

  private static void await(CountDownLatch latch) {
    try {
      latch.await();
    } catch (InterruptedException _) {
      Thread.currentThread().interrupt();
    }
  }
}
