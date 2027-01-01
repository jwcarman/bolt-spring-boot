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
package org.jwcarman.slack.bolt.test;

import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.jwcarman.slack.bolt.annotation.Function;
import org.jwcarman.slack.bolt.annotation.bind.FunctionInput;
import org.jwcarman.slack.bolt.core.reflect.SlackName;
import org.springframework.core.MethodParameter;
import org.springframework.core.ResolvableType;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.annotation.AnnotatedMethod;

import com.slack.api.app_backend.events.payload.EventsApiPayload;
import com.slack.api.bolt.context.builtin.EventContext;
import com.slack.api.model.event.FunctionExecutedEvent;

/**
 * What a method with {@code @Function} takes and returns.
 *
 * @param inputs the inputs
 * @param outputs the components of the record it returns
 * @param hasUnknownOutputs whether the outputs are the keys of a {@code Map} that it returns, or
 *     those that the application completes the step with later
 */
record FunctionSignature(
    List<Parameter> inputs, List<Parameter> outputs, boolean hasUnknownOutputs) {

  /** An input or output. */
  record Parameter(SlackName name, ResolvableType type) {

    private static Parameter input(RecordComponent component) {
      var annotation = component.getAnnotation(FunctionInput.class);
      return annotation == null ? output(component) : named(annotation, typeOf(component));
    }

    private static Parameter output(RecordComponent component) {
      return new Parameter(SlackName.of(component.getName()), typeOf(component));
    }

    private static Parameter named(FunctionInput annotation, ResolvableType type) {
      return new Parameter(SlackName.exactly(annotation.value()), type);
    }

    private static ResolvableType typeOf(RecordComponent component) {
      return ResolvableType.forMethodReturnType(component.getAccessor());
    }
  }

  /** What a parameter can be without an annotation, other than an input. */
  private static final List<Class<?>> REQUESTS =
      List.of(EventsApiPayload.class, EventContext.class, FunctionExecutedEvent.class);

  private static final String BIND_PACKAGE = FunctionInput.class.getPackageName();

  static FunctionSignature of(Method method) {
    var inputs =
        Arrays.stream(new AnnotatedMethod(method).getMethodParameters())
            .flatMap(FunctionSignature::inputsOf)
            .toList();
    var returned = method.getReturnType();
    var outputs =
        returned.isRecord()
            ? Arrays.stream(returned.getRecordComponents()).map(Parameter::output).toList()
            : List.<Parameter>of();
    var completesLater =
        AnnotatedElementUtils.findMergedAnnotation(method, Function.class).completesLater();
    return new FunctionSignature(
        inputs, outputs, completesLater || Map.class.isAssignableFrom(returned));
  }

  private static Stream<Parameter> inputsOf(MethodParameter parameter) {
    var type = ResolvableType.forMethodParameter(parameter);
    var annotation = parameter.getParameterAnnotation(FunctionInput.class);
    if (annotation != null) {
      return Stream.of(Parameter.named(annotation, type));
    }
    var rawType = parameter.getParameterType();
    if (REQUESTS.stream().anyMatch(rawType::isAssignableFrom) || isOtherValue(parameter)) {
      return Stream.empty();
    }
    return rawType.isRecord()
        ? Arrays.stream(rawType.getRecordComponents()).map(Parameter::input)
        : Stream.of(new Parameter(SlackName.of(parameter.getParameter().getName()), type));
  }

  /** Whether an annotation such as {@code @UserId} asks for something that is not an input. */
  private static boolean isOtherValue(MethodParameter parameter) {
    return Arrays.stream(parameter.getParameterAnnotations())
        .anyMatch(annotation -> BIND_PACKAGE.equals(annotation.annotationType().getPackageName()));
  }
}
