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
import java.lang.reflect.Method;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.jwcarman.slack.bolt.annotation.bind.ActionValue;
import org.jwcarman.slack.bolt.annotation.bind.Block;
import org.jwcarman.slack.bolt.annotation.bind.ChannelId;
import org.jwcarman.slack.bolt.annotation.bind.CommandText;
import org.jwcarman.slack.bolt.annotation.bind.Form;
import org.jwcarman.slack.bolt.annotation.bind.MessageText;
import org.jwcarman.slack.bolt.annotation.bind.ResponseUrl;
import org.jwcarman.slack.bolt.annotation.bind.TeamId;
import org.jwcarman.slack.bolt.annotation.bind.TriggerId;
import org.jwcarman.slack.bolt.annotation.bind.UserId;
import org.jwcarman.slack.bolt.annotation.bind.UserName;
import org.springframework.core.MethodParameter;
import org.springframework.core.annotation.AnnotatedMethod;
import org.springframework.core.convert.ConversionService;

import com.slack.api.app_backend.events.payload.EventsApiPayload;
import com.slack.api.bolt.context.Context;
import com.slack.api.bolt.context.builtin.EventContext;
import com.slack.api.bolt.request.builtin.ViewSubmissionRequest;
import com.slack.api.model.event.Event;

/**
 * Factory that creates {@link ParameterBinding} arrays for handler methods by inspecting parameter
 * annotations and types. In a {@code @ViewSubmission} handler, a parameter without an annotation is
 * filled from the modal's inputs, which the {@link ConversionService} converts.
 *
 * @see ParameterBinding
 */
public class ParameterBindingFactory {

  /** Shared empty bindings constant, returned when a method has no parameters. */
  public static final ParameterBinding[] EMPTY_BINDINGS = new ParameterBinding[0];

  /** Shared empty parameters constant, returned when resolving an empty bindings array. */
  public static final Object[] EMPTY_PARAMETERS = new Object[0];

  private static final Map<Class<? extends Annotation>, Function<Class<?>, ParameterBinding>>
      REQUEST_VALUES =
          Map.of(
              UserId.class, UserIdParameterBinding::new,
              UserName.class, UserNameParameterBinding::new,
              TeamId.class, TeamIdParameterBinding::new,
              ChannelId.class, ChannelIdParameterBinding::new,
              TriggerId.class, TriggerIdParameterBinding::new,
              ResponseUrl.class, ResponseUrlParameterBinding::new,
              CommandText.class, CommandTextParameterBinding::new,
              ActionValue.class, ActionValueParameterBinding::new,
              MessageText.class, MessageTextParameterBinding::new);

  private final ConversionService conversionService;

  /**
   * Creates a new factory with the given conversion service.
   *
   * @param conversionService the conversion service for parameter type coercion
   */
  public ParameterBindingFactory(ConversionService conversionService) {
    this.conversionService = conversionService;
  }

  /**
   * Creates parameter bindings for the given handler method by inspecting each parameter's
   * annotations and type.
   *
   * @param <R> the request type
   * @param <C> the context type
   * @param method the handler method to create bindings for
   * @param requestType the expected request class
   * @param contextType the expected context class
   * @return an array of parameter bindings matching the method's parameters
   * @throws IllegalArgumentException if a parameter cannot be bound
   */
  public <R, C extends Context> ParameterBinding[] createBindings(
      Method method, Class<R> requestType, Class<C> contextType) {
    return createBindings(method, requestType, contextType, null);
  }

  /**
   * Creates parameter bindings for a method that handles an event. Its parameters can also be the
   * event itself.
   *
   * @param method the handler method to create bindings for
   * @param eventType the class of the event
   * @return an array of parameter bindings matching the method's parameters
   * @throws IllegalArgumentException if a parameter cannot be bound
   */
  public ParameterBinding[] createEventBindings(Method method, Class<? extends Event> eventType) {
    return createBindings(method, EventsApiPayload.class, EventContext.class, eventType);
  }

  private ParameterBinding[] createBindings(
      Method method,
      Class<?> requestType,
      Class<? extends Context> contextType,
      Class<? extends Event> eventType) {
    var parameterCount = method.getParameterCount();
    if (parameterCount == 0) {
      return EMPTY_BINDINGS;
    }
    // Includes the annotations of the interface or superclass method this one implements.
    var parameters = new AnnotatedMethod(method).getMethodParameters();
    var bindings = new ParameterBinding[parameterCount];
    for (int i = 0; i < parameters.length; i++) {
      var parameter = parameters[i];
      bindings[i] = resolveParameter(parameter, requestType, contextType, eventType);
    }
    return bindings;
  }

  /**
   * Resolves an array of parameter bindings into concrete argument values for method invocation.
   * This method is stateless and kept static for use by {@code AbstractMethodBinding}.
   *
   * @param parameterBindings the bindings to resolve
   * @param request the current request object
   * @param context the current context object
   * @return an array of resolved parameter values
   */
  public static Object[] resolve(
      ParameterBinding[] parameterBindings, Object request, Object context) {
    if (parameterBindings.length == 0) {
      return EMPTY_PARAMETERS;
    }
    var parameters = new Object[parameterBindings.length];
    for (int i = 0; i < parameterBindings.length; i++) {
      parameters[i] = parameterBindings[i].resolve(request, context);
    }
    return parameters;
  }

  private ParameterBinding resolveParameter(
      MethodParameter parameter,
      Class<?> requestType,
      Class<? extends Context> contextType,
      Class<? extends Event> eventType) {
    return annotated(parameter, requestType, eventType)
        .or(() -> byType(parameter, requestType, contextType, eventType))
        .or(() -> input(parameter, requestType))
        .orElseThrow(
            () ->
                new IllegalArgumentException(
                    String.format(
                        "Unable to bind to parameter %s of %s: it is not annotated, and is not one"
                            + " of %s.",
                        parameter.getParameter(),
                        parameter.getMethod(),
                        choices(requestType, contextType, eventType))));
  }

  private Optional<ParameterBinding> annotated(
      MethodParameter parameter, Class<?> requestType, Class<? extends Event> eventType) {
    for (var entry : REQUEST_VALUES.entrySet()) {
      if (parameter.hasParameterAnnotation(entry.getKey())) {
        // the text of a message depends on the event
        var source =
            MessageText.class.equals(entry.getKey()) && eventType != null ? eventType : requestType;
        return Optional.of(requestValue(parameter, entry.getKey(), entry.getValue(), source));
      }
    }
    if (parameter.hasParameterAnnotation(Form.class)) {
      requireSubmission(parameter, Form.class, requestType);
      return Optional.of(new FormParameterBinding(parameter.getParameterType(), conversionService));
    }
    return Optional.ofNullable(parameter.getParameterAnnotation(Block.class))
        .map(
            block -> {
              requireSubmission(parameter, Block.class, requestType);
              return block(block.value().isEmpty() ? nameOf(parameter) : block.value(), parameter);
            });
  }

  private ParameterBinding block(String blockName, MethodParameter parameter) {
    return parameter.getParameterType().isRecord()
        ? new BlockParameterBinding(blockName, parameter.getParameterType(), conversionService)
        : new BlockValueParameterBinding(blockName, parameter, conversionService);
  }

  private static Optional<ParameterBinding> byType(
      MethodParameter parameter,
      Class<?> requestType,
      Class<? extends Context> contextType,
      Class<? extends Event> eventType) {
    if (accepts(parameter, requestType)) {
      return Optional.of((request, context) -> request);
    }
    if (accepts(parameter, contextType)) {
      return Optional.of((request, context) -> context);
    }
    if (eventType != null && accepts(parameter, eventType)) {
      return Optional.of((request, context) -> ((EventsApiPayload<?>) request).getEvent());
    }
    return Optional.empty();
  }

  /** A parameter that a modal's inputs fill. */
  private Optional<ParameterBinding> input(MethodParameter parameter, Class<?> requestType) {
    var type = parameter.getParameterType();
    if (!ViewSubmissionRequest.class.equals(requestType) || Object.class.equals(type)) {
      return Optional.empty();
    }
    if (type.isRecord()) {
      return Optional.of(new FormParameterBinding(type, conversionService));
    }
    return InputField.canBecome(type, conversionService)
        ? Optional.of(
            new FormValueParameterBinding(nameOf(parameter), parameter, conversionService))
        : Optional.empty();
  }

  /** What a parameter without an annotation can be, for an error message. */
  private static String choices(
      Class<?> requestType, Class<?> contextType, Class<? extends Event> eventType) {
    var types =
        Stream.of(requestType, contextType, eventType)
            .filter(Objects::nonNull)
            .map(Class::getSimpleName)
            .collect(Collectors.joining(", "));
    return ViewSubmissionRequest.class.equals(requestType)
        ? types + ", a record of the modal's inputs, or a type Spring can convert an input to"
        : types;
  }

  private static String nameOf(MethodParameter parameter) {
    if (!parameter.getParameter().isNamePresent()) {
      throw new IllegalArgumentException(
          String.format(
              "%s has a parameter without a name. Compile it with the -parameters flag.",
              parameter.getMethod()));
    }
    return parameter.getParameter().getName();
  }

  private static void requireSubmission(
      MethodParameter parameter, Class<? extends Annotation> annotationType, Class<?> requestType) {
    if (!ViewSubmissionRequest.class.equals(requestType)) {
      throw unsupported(parameter, annotationType, requestType, null);
    }
  }

  private static ParameterBinding requestValue(
      MethodParameter parameter,
      Class<? extends Annotation> annotationType,
      Function<Class<?>, ParameterBinding> bindingFor,
      Class<?> type) {
    ParameterBinding binding;
    try {
      binding = bindingFor.apply(type);
    } catch (IllegalArgumentException e) {
      throw unsupported(parameter, annotationType, type, e);
    }
    if (!parameter.getParameterType().isAssignableFrom(String.class)) {
      throw new IllegalArgumentException(
          String.format(
              "The @%s parameter of %s must be a String, not %s.",
              annotationType.getSimpleName(),
              parameter.getMethod(),
              parameter.getParameterType().getSimpleName()));
    }
    return binding;
  }

  /** {@code Object} accepts everything, so it says nothing about what the handler wants. */
  private static boolean accepts(MethodParameter parameter, Class<?> argumentType) {
    var type = parameter.getParameterType();
    return !Object.class.equals(type) && type.isAssignableFrom(argumentType);
  }

  private static IllegalArgumentException unsupported(
      MethodParameter parameter,
      Class<? extends Annotation> annotationType,
      Class<?> requestType,
      Exception cause) {
    return new IllegalArgumentException(
        String.format(
            "The @%s parameter of %s has no value: a %s does not have one.",
            annotationType.getSimpleName(), parameter.getMethod(), requestType.getSimpleName()),
        cause);
  }
}
