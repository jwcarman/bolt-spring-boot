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

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import org.jwcarman.slack.bolt.annotation.bind.FunctionInput;
import org.jwcarman.slack.bolt.core.FunctionFailedException;
import org.jwcarman.slack.bolt.core.reflect.SlackName;
import org.jwcarman.slack.bolt.core.reflect.Types;
import org.springframework.core.MethodParameter;
import org.springframework.core.convert.ConversionService;

import com.slack.api.app_backend.events.payload.EventsApiPayload;
import com.slack.api.model.event.FunctionExecutedEvent;
import com.slack.api.model.event.FunctionExecutedEvent.FunctionParameter;
import com.slack.api.model.event.FunctionExecutedEvent.InputValue;

/**
 * A parameter, or a component of a record, that an input of a workflow function fills.
 *
 * @param name the parameter's name
 * @param exactName the value of {@link FunctionInput}, or {@code null}
 * @param type the parameter's type
 */
record FunctionInputField(SlackName name, String exactName, InputType type) {

  /** Fills a record with all the inputs. */
  static ParameterBinding all(Class<?> recordType, ConversionService conversionService) {
    var fields =
        Stream.of(recordType.getRecordComponents())
            .map(
                component ->
                    new FunctionInputField(
                        SlackName.of(component.getName()),
                        exactName(component.getAnnotation(FunctionInput.class)),
                        InputType.of(component, conversionService)))
            .toList();
    var factory = Types.recordFactory(recordType);
    return (request, context) ->
        factory.apply(fields.stream().map(field -> field.read(event(request))).toArray());
  }

  /** Fills a parameter with one input. */
  static ParameterBinding one(
      String name, MethodParameter parameter, ConversionService conversionService) {
    var field =
        new FunctionInputField(
            SlackName.of(name),
            exactName(parameter.getParameterAnnotation(FunctionInput.class)),
            InputType.of(parameter, conversionService));
    return (request, context) -> field.read(event(request));
  }

  private static String exactName(FunctionInput annotation) {
    return annotation == null ? null : annotation.value();
  }

  private static FunctionExecutedEvent event(Object request) {
    return (FunctionExecutedEvent) ((EventsApiPayload<?>) request).getEvent();
  }

  private Object read(FunctionExecutedEvent event) {
    var inputs = Optional.ofNullable(event.getInputs()).orElseGet(Map::of);
    // Slack leaves out an optional input without a value, but still declares it
    var names = new LinkedHashSet<>(inputs.keySet());
    Stream.ofNullable(event.getFunction().getInputParameters())
        .flatMap(Collection::stream)
        .map(FunctionParameter::getName)
        .forEach(names::add);
    return type.convert(rawValue(inputs.get(find(names))));
  }

  private String find(Set<String> names) {
    var found =
        exactName == null ? name.findIn(names) : Optional.of(exactName).filter(names::contains);
    return found.orElseThrow(
        () ->
            new FunctionFailedException(
                String.format(
                    "No input for '%s'. The function has these: %s. A parameter for anything else"
                        + " needs an annotation, such as @TeamId.",
                    exactName == null ? name : exactName, names)));
  }

  private Object rawValue(InputValue input) {
    if (input == null) {
      return null;
    }
    List<String> several = input.getStringValues();
    if (several == null && input.getStringValue() == null) {
      throw new FunctionFailedException(
          String.format("The input for '%s' has a type that Slack's SDK cannot read.", name));
    }
    return several == null ? type.text(input.getStringValue()) : several;
  }
}
