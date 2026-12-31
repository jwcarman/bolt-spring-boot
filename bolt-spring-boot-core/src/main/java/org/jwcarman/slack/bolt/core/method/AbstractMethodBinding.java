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
import java.lang.reflect.Method;

import org.jwcarman.slack.bolt.core.parameter.ParameterBinding;

import com.slack.api.bolt.context.Context;
import com.slack.api.bolt.response.Response;
import com.slack.api.methods.SlackApiException;

/**
 * Base class for method bindings that handles parameter resolution and method invocation.
 *
 * @param <T> the handler method return type
 * @param <R> the request type
 * @param <C> the context type
 */
public abstract class AbstractMethodBinding<T, R, C extends Context>
    implements MethodBinding<R, C> {

  private final HandlerMethod<T> handler;

  AbstractMethodBinding(
      Object target, Method method, Class<T> returnType, ParameterBinding[] parameterBindings) {
    if (!returnType.isAssignableFrom(method.getReturnType())) {
      throw new IllegalArgumentException(
          String.format("Method %s does not return expected type %s", method, returnType));
    }
    this.handler = new HandlerMethod<>(target, method, returnType, parameterBindings);
  }

  @Override
  public Response invoke(R request, C ctx) throws IOException, SlackApiException {
    return toResponse(ctx, handler.call(request, ctx));
  }

  /**
   * Converts the handler method's return value to a Bolt Response.
   *
   * @param ctx the Bolt context
   * @param returnValue the value returned by the handler method
   * @return the Bolt response
   */
  protected abstract Response toResponse(C ctx, T returnValue);
}
