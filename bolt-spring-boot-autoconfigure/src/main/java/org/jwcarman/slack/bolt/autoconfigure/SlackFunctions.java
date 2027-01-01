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
import java.util.concurrent.RejectedExecutionException;

import org.springframework.beans.factory.DisposableBean;
import org.springframework.context.SmartLifecycle;

/**
 * Runs workflow functions in the background, each on a virtual thread. When the application stops,
 * it waits for those that are still running, as long as {@code
 * spring.lifecycle.timeout-per-shutdown-phase} says.
 *
 * <p>It is no {@code Executor}: with one of those in the context, Spring Boot would not configure
 * its own.
 */
final class SlackFunctions implements SmartLifecycle, DisposableBean {

  /** Stops once no more requests come in: after the web server has drained, before it stops. */
  private static final int PHASE = SmartLifecycle.DEFAULT_PHASE - 1536;

  private final ExecutorService executor =
      Executors.newThreadPerTaskExecutor(Thread.ofVirtual().name("slack-function-", 1).factory());

  /** Has one party for each running function, and stays in use when there is none. */
  private final Phaser running =
      new Phaser() {
        @Override
        protected boolean onAdvance(int phase, int registeredParties) {
          return false;
        }
      };

  private volatile boolean started;

  void run(Runnable function) {
    running.register();
    try {
      executor.execute(
          () -> {
            try {
              function.run();
            } finally {
              running.arriveAndDeregister();
            }
          });
    } catch (RejectedExecutionException e) {
      running.arriveAndDeregister();
      throw e;
    }
  }

  @Override
  public int getPhase() {
    return PHASE;
  }

  @Override
  public void start() {
    started = true;
  }

  /** Waits for the running functions, without holding up the shutdown of the other beans. */
  @Override
  public void stop(Runnable callback) {
    started = false;
    Thread.ofVirtual()
        .name("slack-functions-stop")
        .start(
            () -> {
              awaitRunning();
              callback.run();
            });
  }

  @Override
  public void stop() {
    started = false;
  }

  @Override
  public boolean isRunning() {
    return started;
  }

  /**
   * Joins the running functions and leaves at once, to wait until the last of them has left too.
   */
  private void awaitRunning() {
    running.register();
    running.awaitAdvance(running.arriveAndDeregister());
  }

  /** Interrupts the functions that took too long. */
  @Override
  public void destroy() {
    executor.shutdownNow();
    running.forceTermination();
  }
}
