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
package org.jwcarman.slack.bolt.core.registrar;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.jwcarman.slack.bolt.core.method.MethodBinding;

import com.slack.api.bolt.context.Context;

/**
 * The handlers of one annotation, each for an ID or for a pattern of IDs. Bolt calls any of the
 * handlers that match a request, in no particular order. So this keeps the patterns off the IDs
 * that have a handler of their own, and makes it an error when two patterns match the same ID.
 *
 * @param <R> the request type
 * @param <C> the context type
 */
final class IdHandlers<R, C extends Context> {

  /** Reads the ID in a request. */
  @FunctionalInterface
  interface RequestId<R> {
    String of(R request);
  }

  private record PatternHandler<R, C extends Context>(
      Pattern pattern, Method method, MethodBinding<R, C> binding) {}

  private final String annotation;
  private final RequestId<R> requestId;
  private final Map<String, MethodBinding<R, C>> byId = new LinkedHashMap<>();
  private final List<PatternHandler<R, C>> byPattern = new ArrayList<>();

  /**
   * Creates the handlers of an annotation.
   *
   * @param annotation the annotation, for messages
   * @param requestId reads the ID in a request
   */
  IdHandlers(String annotation, RequestId<R> requestId) {
    this.annotation = annotation;
    this.requestId = requestId;
  }

  String annotation() {
    return annotation;
  }

  void add(String id, MethodBinding<R, C> binding) {
    byId.put(id, binding);
  }

  void add(Pattern pattern, Method method, MethodBinding<R, C> binding) {
    byPattern.add(new PatternHandler<>(pattern, method, binding));
  }

  void register(BiConsumer<Pattern, MethodBinding<R, C>> registration) {
    byId.forEach((id, binding) -> registration.accept(Pattern.compile(Pattern.quote(id)), binding));
    byPattern.forEach(
        handler ->
            registration.accept(
                withoutHandledIds(handler.pattern()),
                (request, context) -> {
                  requireOnePattern(requestId.of(request));
                  return handler.binding().invoke(request, context);
                }));
  }

  /** Bolt only takes a pattern, so the IDs to leave out have to be part of it. */
  private Pattern withoutHandledIds(Pattern pattern) {
    if (byId.isEmpty()) {
      return pattern;
    }
    var handled = byId.keySet().stream().map(Pattern::quote).collect(Collectors.joining("|"));
    return Pattern.compile("(?!(?:" + handled + ")\\z)(?:" + pattern.pattern() + ")");
  }

  private void requireOnePattern(String id) {

    var matching =
        byPattern.stream().filter(handler -> handler.pattern().matcher(id).matches()).toList();
    if (matching.size() > 1) {
      throw new IllegalStateException(
          String.format(
              "The patterns of several %s handlers match '%s': %s",
              annotation, id, matching.stream().map(PatternHandler::method).toList()));
    }
  }
}
