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
package org.jwcarman.slack.bolt.core.method;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;

import org.jwcarman.slack.bolt.core.FunctionFailedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.slack.api.app_backend.events.payload.EventsApiPayload;
import com.slack.api.bolt.context.builtin.EventContext;
import com.slack.api.bolt.response.Response;
import com.slack.api.methods.SlackApiException;
import com.slack.api.model.event.FunctionExecutedEvent;

/**
 * Runs a workflow function in the background, since Slack wants its acknowledgement within three
 * seconds, and tells Slack how the step ended.
 */
final class FunctionMethodBinding
    implements MethodBinding<EventsApiPayload<FunctionExecutedEvent>, EventContext> {

  private static final Logger log = LoggerFactory.getLogger(FunctionMethodBinding.class);

  private static final String UNEXPECTED =
      "Something went wrong. The application's log has the details.";

  private final HandlerMethod<?> handler;
  private final FunctionOutputs outputs;
  private final Executor executor;

  /**
   * Creates the binding.
   *
   * @param handler the method
   * @param outputs reads the outputs, or {@code null} if the application completes the step later
   * @param executor runs the method
   */
  FunctionMethodBinding(HandlerMethod<?> handler, FunctionOutputs outputs, Executor executor) {
    this.handler = handler;
    this.outputs = outputs;
    this.executor = executor;
  }

  @Override
  public Response invoke(EventsApiPayload<FunctionExecutedEvent> request, EventContext ctx) {
    executor.execute(() -> run(request, ctx));
    return ctx.ack();
  }

  /** A task also keeps an {@link Error}, which would otherwise leave the step unfinished. */
  private void run(EventsApiPayload<FunctionExecutedEvent> request, EventContext ctx) {
    var step =
        new FutureTask<Void>(
            () -> {
              callAndComplete(request, ctx);
              return null;
            });
    step.run();
    if (step.state() == Future.State.FAILED) {
      var failure = step.exceptionNow();
      log(request.getEvent().getFunction().getCallbackId(), failure);
      fail(ctx, message(failure));
    }
  }

  private void callAndComplete(EventsApiPayload<FunctionExecutedEvent> request, EventContext ctx)
      throws Exception {
    var returned = handler.call(request, ctx);
    if (outputs != null) {
      complete(ctx, outputs.of(returned, request.getEvent()));
    }
  }

  /** A failure that explains itself needs no stack trace, unless something else caused it. */
  private static void log(String callbackId, Throwable e) {
    if (e instanceof FunctionFailedException && e.getCause() == null) {
      log.warn("The workflow function '{}' failed: {}", callbackId, e.getMessage());
    } else {
      log.error("The workflow function '{}' failed", callbackId, e);
    }
  }

  /** The step would never end if Slack rejects the outputs, so that fails it. */
  private static void complete(EventContext ctx, Map<String, Object> values)
      throws IOException, SlackApiException {
    var answer = ctx.complete(values);
    if (!answer.isOk()) {
      throw new FunctionFailedException(
          String.format("Slack rejected the outputs %s: %s", values.keySet(), answer.getError()));
    }
  }

  private static void fail(EventContext ctx, String message) {
    try {
      var answer = ctx.fail(message);
      if (!answer.isOk()) {
        log.error("Slack was not told that the workflow function failed: {}", answer.getError());
      }
    } catch (IOException | SlackApiException | RuntimeException e) {
      log.error("Slack was not told that the workflow function failed", e);
    }
  }

  /** Any other message may hold details that are not meant for the people in Slack. */
  private static String message(Throwable e) {
    return e instanceof FunctionFailedException ? e.getMessage() : UNEXPECTED;
  }
}
