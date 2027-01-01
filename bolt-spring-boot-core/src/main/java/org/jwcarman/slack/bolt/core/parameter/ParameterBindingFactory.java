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
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.jwcarman.slack.bolt.annotation.bind.ActionValue;
import org.jwcarman.slack.bolt.annotation.bind.Block;
import org.jwcarman.slack.bolt.annotation.bind.ChannelId;
import org.jwcarman.slack.bolt.annotation.bind.CommandText;
import org.jwcarman.slack.bolt.annotation.bind.Form;
import org.jwcarman.slack.bolt.annotation.bind.FunctionInput;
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
import com.slack.api.model.event.FunctionExecutedEvent;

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

  /**
   * Bolt's context has these for other events, but Slack does not say who runs a step, or where.
   */
  private static final Set<Class<? extends Annotation>> NOT_IN_FUNCTIONS =
      Set.of(UserId.class, ChannelId.class);

  /** The annotations of every {@link InputResolver}. */
  private static final List<Class<? extends Annotation>> INPUT_ANNOTATIONS =
      List.of(Form.class, Block.class, FunctionInput.class);

  /** What one type of handler is called with. The event type is {@code null} without an event. */
  private record Requests(
      Class<?> requestType,
      Class<? extends Context> contextType,
      Class<? extends Event> eventType,
      InputResolver inputs) {

    /** What a parameter without an annotation can be, for an error message. */
    private String choices() {
      var types =
          Stream.of(requestType, contextType, eventType)
              .filter(Objects::nonNull)
              .map(Class::getSimpleName)
              .collect(Collectors.joining(", "));
      return inputs.annotations().isEmpty()
          ? types
          : types + ", a record of the inputs, or a type Spring can convert an input to";
    }
  }

  private final InputResolver modalInputs;
  private final InputResolver functionInputs;

  /**
   * Creates a new factory with the given conversion service.
   *
   * @param conversionService the conversion service for parameter type coercion
   */
  public ParameterBindingFactory(ConversionService conversionService) {
    this.modalInputs = new ModalInputResolver(conversionService);
    this.functionInputs = new FunctionInputResolver(conversionService);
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
    return createBindings(
        method,
        new Requests(
            requestType,
            contextType,
            null,
            ViewSubmissionRequest.class.equals(requestType) ? modalInputs : InputResolver.NONE));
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
    return createBindings(
        method,
        new Requests(EventsApiPayload.class, EventContext.class, eventType, InputResolver.NONE));
  }

  /**
   * Creates parameter bindings for a method that is a workflow function. Its parameters can also be
   * the function's inputs.
   *
   * @param method the handler method to create bindings for
   * @return an array of parameter bindings matching the method's parameters
   * @throws IllegalArgumentException if a parameter cannot be bound
   */
  public ParameterBinding[] createFunctionBindings(Method method) {
    return createBindings(
        method,
        new Requests(
            EventsApiPayload.class,
            EventContext.class,
            FunctionExecutedEvent.class,
            functionInputs));
  }

  private static ParameterBinding[] createBindings(Method method, Requests requests) {
    var parameterCount = method.getParameterCount();
    if (parameterCount == 0) {
      return EMPTY_BINDINGS;
    }
    // Includes the annotations of the interface or superclass method this one implements.
    var parameters = new AnnotatedMethod(method).getMethodParameters();
    var bindings = new ParameterBinding[parameterCount];
    for (int i = 0; i < parameters.length; i++) {
      var parameter = parameters[i];
      bindings[i] = resolveParameter(parameter, requests);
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

  private static ParameterBinding resolveParameter(MethodParameter parameter, Requests requests) {
    return annotated(parameter, requests)
        .or(() -> byType(parameter, requests))
        .or(() -> input(parameter, requests))
        .orElseThrow(
            () ->
                new IllegalArgumentException(
                    String.format(
                        "Unable to bind to parameter %s of %s: it is not one of %s.",
                        parameter.getParameter(), parameter.getMethod(), requests.choices())));
  }

  private static Optional<ParameterBinding> annotated(
      MethodParameter parameter, Requests requests) {
    for (var entry : REQUEST_VALUES.entrySet()) {
      if (parameter.hasParameterAnnotation(entry.getKey())) {
        requireSent(parameter, entry.getKey(), requests);
        // the text of a message depends on the event
        var source =
            MessageText.class.equals(entry.getKey()) && requests.eventType() != null
                ? requests.eventType()
                : requests.requestType();
        return Optional.of(requestValue(parameter, entry.getKey(), entry.getValue(), source));
      }
    }
    for (var annotationType : INPUT_ANNOTATIONS) {
      if (parameter.hasParameterAnnotation(annotationType)) {
        if (!requests.inputs().annotations().contains(annotationType)) {
          throw unsupported(parameter, annotationType, requests.requestType(), null);
        }
        return requests.inputs().resolve(parameter);
      }
    }
    return Optional.empty();
  }

  private static void requireSent(
      MethodParameter parameter, Class<? extends Annotation> annotationType, Requests requests) {
    if (FunctionExecutedEvent.class.equals(requests.eventType())
        && NOT_IN_FUNCTIONS.contains(annotationType)) {
      throw new IllegalArgumentException(
          String.format(
              "The @%s parameter of %s has no value: Slack does not send it to a workflow"
                  + " function. Declare an input for it in the manifest.",
              annotationType.getSimpleName(), parameter.getMethod()));
    }
  }

  private static Optional<ParameterBinding> byType(MethodParameter parameter, Requests requests) {
    if (accepts(parameter, requests.requestType())) {
      return Optional.of((request, context) -> request);
    }
    if (accepts(parameter, requests.contextType())) {
      return Optional.of((request, context) -> context);
    }
    if (requests.eventType() != null && accepts(parameter, requests.eventType())) {
      return Optional.of((request, context) -> ((EventsApiPayload<?>) request).getEvent());
    }
    return Optional.empty();
  }

  /** {@code Object} says nothing about which input the handler wants. */
  private static Optional<ParameterBinding> input(MethodParameter parameter, Requests requests) {
    return Object.class.equals(parameter.getParameterType())
        ? Optional.empty()
        : requests.inputs().resolve(parameter);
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
