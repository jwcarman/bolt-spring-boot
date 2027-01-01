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

import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.jwcarman.slack.bolt.core.FunctionFailedException;
import org.jwcarman.slack.bolt.core.reflect.SlackName;
import org.springframework.util.ReflectionUtils;

import com.slack.api.model.event.FunctionExecutedEvent;
import com.slack.api.model.event.FunctionExecutedEvent.FunctionParameter;

/** Turns what a workflow function returns, a record, a {@code Map} or nothing, into its outputs. */
final class FunctionOutputs {

  private record Output(SlackName name, Method accessor) {

    private static Output of(RecordComponent component) {
      var accessor = component.getAccessor();
      ReflectionUtils.makeAccessible(accessor);
      return new Output(SlackName.of(component.getName()), accessor);
    }
  }

  /** Empty for a {@code Map}, which names its outputs itself. */
  private final List<Output> outputs;

  FunctionOutputs(Class<?> returnType) {
    this.outputs =
        returnType.isRecord()
            ? Arrays.stream(returnType.getRecordComponents()).map(Output::of).toList()
            : List.of();
  }

  Map<String, Object> of(Object returned, FunctionExecutedEvent event) {
    return switch (returned) {
      case null -> Map.of();
      case Map<?, ?> map -> object(map);
      default -> fromRecord(returned, event);
    };
  }

  private Map<String, Object> fromRecord(Object returned, FunctionExecutedEvent event) {
    var declared =
        Optional.ofNullable(event.getFunction().getOutputParameters()).orElseGet(List::of).stream()
            .map(FunctionParameter::getName)
            .collect(Collectors.toSet());
    var values = new LinkedHashMap<String, Object>();
    for (var output : outputs) {
      var name = find(output.name(), declared);
      var value = value(ReflectionUtils.invokeMethod(output.accessor(), returned));
      if (value != null) {
        values.put(name, value);
      }
    }
    return values;
  }

  private static String find(SlackName name, Set<String> declared) {
    return name.findIn(declared)
        .orElseThrow(
            () ->
                new FunctionFailedException(
                    String.format(
                        "No output for '%s'. The function has these: %s", name, declared)));
  }

  /** The value as Slack takes it: text, a number, a boolean or a list of those. */
  private static Object value(Object value) {
    return switch (value) {
      case null -> null;
      case Number number -> number;
      case Boolean bool -> bool;
      case Enum<?> constant -> constant.name();
      case Instant instant -> instant.getEpochSecond();
      case Collection<?> values -> values.stream().map(FunctionOutputs::value).toList();
      case Map<?, ?> map -> object(map);
      default -> value.toString();
    };
  }

  private static Map<String, Object> object(Map<?, ?> map) {
    var values = new LinkedHashMap<String, Object>();
    map.forEach((name, value) -> values.put(String.valueOf(name), value(value)));
    return values;
  }
}
