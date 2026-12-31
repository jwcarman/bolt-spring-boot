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
import org.jwcarman.slack.bolt.core.parameter.ParameterBindingFactory;
import org.jwcarman.slack.bolt.core.reflect.Methods;
import org.springframework.aop.support.AopUtils;
import org.springframework.util.ReflectionUtils;

import com.slack.api.methods.SlackApiException;

/** A method of a controller, and where its arguments come from. */
final class HandlerMethod<T> {

  private final Object target;
  private final Method method;
  private final Class<T> returnType;
  private final ParameterBinding[] parameterBindings;

  HandlerMethod(
      Object target, Method method, Class<T> returnType, ParameterBinding[] parameterBindings) {
    this.target = target;
    // The method was found on the controller's class. A proxy may offer it through an interface.
    this.method = AopUtils.selectInvocableMethod(method, target.getClass());
    ReflectionUtils.makeAccessible(this.method);
    this.returnType = returnType;
    this.parameterBindings = parameterBindings;
  }

  T call(Object request, Object context) throws IOException, SlackApiException {
    var arguments = ParameterBindingFactory.resolve(parameterBindings, request, context);
    return Methods.invoke(returnType, target, method, arguments);
  }
}
