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
package org.jwcarman.slack.bolt.autoconfigure.method;

import java.io.IOException;
import java.lang.reflect.Method;

import org.jwcarman.slack.bolt.autoconfigure.parameter.ParameterBinding;
import org.jwcarman.slack.bolt.autoconfigure.parameter.ParameterBindingFactory;
import org.jwcarman.slack.bolt.autoconfigure.reflect.Methods;
import org.springframework.aop.support.AopUtils;
import org.springframework.util.ReflectionUtils;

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

  private final Object target;
  private final Method method;
  private final Class<T> returnType;
  private final ParameterBinding[] parameterBindings;

  AbstractMethodBinding(
      Object target, Method method, Class<T> returnType, ParameterBinding[] parameterBindings) {
    if (!returnType.isAssignableFrom(method.getReturnType())) {
      throw new IllegalArgumentException(
          String.format("Method %s does not return expected type %s", method, returnType));
    }
    this.target = target;
    // The method was found on the controller's class. A proxy may offer it through an interface.
    this.method = AopUtils.selectInvocableMethod(method, target.getClass());
    ReflectionUtils.makeAccessible(this.method);
    this.returnType = returnType;
    this.parameterBindings = parameterBindings;
  }

  @Override
  public Response invoke(R request, C ctx) throws IOException, SlackApiException {
    var parameters = ParameterBindingFactory.resolve(parameterBindings, request, ctx);
    var returnValue = Methods.invoke(returnType, target, method, parameters);
    return toResponse(ctx, returnValue);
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
