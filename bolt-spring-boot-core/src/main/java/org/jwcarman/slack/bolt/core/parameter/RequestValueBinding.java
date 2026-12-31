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
package org.jwcarman.slack.bolt.core.parameter;

import java.lang.annotation.Annotation;
import java.util.Arrays;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Function;

import com.slack.api.app_backend.events.payload.EventsApiPayload;
import com.slack.api.bolt.context.builtin.EventContext;
import com.slack.api.model.event.Event;

/**
 * Reads one text value, such as the user's ID, from the requests of a handler. The type of the
 * requests is known at startup, so that is when the way to read them is chosen, and when a handler
 * that asks for a value its requests never have is rejected.
 */
abstract class RequestValueBinding implements ParameterBinding {

  private final BiFunction<Object, Object, String> value;

  /** Chooses the reader for the type: that of the requests, or of the events in them. */
  RequestValueBinding(
      Class<? extends Annotation> annotationType, Class<?> type, Reader... readers) {
    this.value =
        Arrays.stream(readers)
            .filter(reader -> reader.type().isAssignableFrom(type))
            .findFirst()
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        String.format(
                            "A %s has no value for @%s.",
                            type.getSimpleName(), annotationType.getSimpleName())))
            .value();
  }

  @Override
  public final String resolve(Object request, Object context) {
    return value.apply(request, context);
  }

  /** How to read the value from a request, or an event in one, of a type and from its context. */
  record Reader(Class<?> type, BiFunction<Object, Object, String> value) {

    /** Reads the value from another part of the same request when this one does not have it. */
    Reader or(Reader other) {
      return new Reader(
          type,
          (request, context) ->
              Optional.ofNullable(value.apply(request, context))
                  .orElseGet(() -> other.value().apply(request, context)));
    }
  }

  static <R> Reader from(Class<R> requestType, Function<R, String> value) {
    return new Reader(requestType, (request, context) -> value.apply(requestType.cast(request)));
  }

  /** Reads the value from a part of the request, and gives {@code null} when the part is absent. */
  static <R, P> Reader from(Class<R> requestType, Function<R, P> part, Function<P, String> value) {
    return from(
        requestType, request -> Optional.ofNullable(part.apply(request)).map(value).orElse(null));
  }

  /** Reads the value from what Bolt has already worked out about an event. */
  static Reader fromEvent(Function<EventContext, String> value) {
    return new Reader(
        EventsApiPayload.class, (request, context) -> value.apply((EventContext) context));
  }

  /** Reads the value from events of one type. */
  static <E extends Event> Reader fromEventOf(Class<E> eventType, Function<E, String> value) {
    return new Reader(
        eventType,
        (request, context) ->
            value.apply(eventType.cast(((EventsApiPayload<?>) request).getEvent())));
  }

  /** Reads the value from an event as Slack sent it. */
  static Reader fromEventPayload(Function<EventsApiPayload<?>, String> value) {
    return new Reader(
        EventsApiPayload.class, (request, context) -> value.apply((EventsApiPayload<?>) request));
  }
}
