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
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Future;

import org.jwcarman.slack.bolt.core.parameter.ParameterBinding;
import org.jwcarman.slack.bolt.core.parameter.ParameterBindingFactory;

import com.slack.api.app_backend.events.payload.EventsApiPayload;
import com.slack.api.bolt.context.Context;
import com.slack.api.bolt.context.builtin.EventContext;
import com.slack.api.bolt.request.builtin.ViewSubmissionRequest;
import com.slack.api.bolt.response.Response;
import com.slack.api.model.event.Event;

/**
 * Factory that creates {@link MethodBinding} instances by delegating parameter resolution to a
 * {@link ParameterBindingFactory} and selecting the appropriate binding implementation based on the
 * method's return type.
 *
 * @see MethodBinding
 * @see ParameterBindingFactory
 */
public class MethodBindingFactory {

  private final ParameterBindingFactory parameterBindingFactory;

  /**
   * Creates a new factory with the given parameter binding factory.
   *
   * @param parameterBindingFactory the factory used to create parameter bindings
   */
  public MethodBindingFactory(ParameterBindingFactory parameterBindingFactory) {
    this.parameterBindingFactory = parameterBindingFactory;
  }

  /**
   * Creates a {@link MethodBinding} for the given bean method, choosing the correct implementation
   * based on the method's return type ({@link Response}, {@link String}, {@code void}, or JSON
   * fallback).
   *
   * @param <R> the request type
   * @param <C> the context type
   * @param bean the target bean instance
   * @param method the handler method
   * @param requestType the expected request class
   * @param contextType the expected context class
   * @return a method binding that can invoke the handler
   * @throws IllegalArgumentException if Slack has no use for what the method returns
   */
  public <R, C extends Context> MethodBinding<R, C> create(
      Object bean, Method method, Class<R> requestType, Class<C> contextType) {
    if (ViewSubmissionRequest.class.equals(requestType)
        && String.class.equals(method.getReturnType())) {
      throw new IllegalArgumentException(
          String.format(
              "%s returns a String, but Slack rejects text in reply to a @ViewSubmission. Return"
                  + " void to close the modal, or a Response or a response_action object.",
              method));
    }
    return create(
        bean, method, parameterBindingFactory.createBindings(method, requestType, contextType));
  }

  /**
   * Creates a {@link MethodBinding} for a bean method that handles an event. The method may take
   * the event itself.
   *
   * @param <E> the event type
   * @param bean the target bean instance
   * @param method the handler method
   * @param eventType the class of the event
   * @return a method binding that can invoke the handler
   * @throws IllegalArgumentException if a parameter cannot be bound, or Slack has no use for what
   *     the method returns
   */
  public <E extends Event> MethodBinding<EventsApiPayload<E>, EventContext> createForEvent(
      Object bean, Method method, Class<E> eventType) {
    return create(bean, method, parameterBindingFactory.createEventBindings(method, eventType));
  }

  private static <R, C extends Context> MethodBinding<R, C> create(
      Object bean, Method method, ParameterBinding[] parameterBindings) {
    var returnType = method.getReturnType();
    if (Response.class.equals(returnType)) {
      return new ResponseMethodBinding<>(bean, method, parameterBindings);
    }
    if (String.class.equals(returnType)) {
      return new StringMethodBinding<>(bean, method, parameterBindings);
    }
    if (Void.TYPE.equals(returnType)) {
      return new VoidMethodBinding<>(bean, method, parameterBindings);
    }
    if (returnType.isPrimitive() || isAsynchronous(returnType)) {
      throw new IllegalArgumentException(
          String.format(
              "%s returns %s, which is not a reply Slack can use. Return void, a String, a Response"
                  + " or an object to send as JSON.",
              method, returnType.getSimpleName()));
    }
    return new JsonMethodBinding<>(bean, method, parameterBindings);
  }

  private static boolean isAsynchronous(Class<?> type) {
    return Future.class.isAssignableFrom(type) || CompletionStage.class.isAssignableFrom(type);
  }
}
