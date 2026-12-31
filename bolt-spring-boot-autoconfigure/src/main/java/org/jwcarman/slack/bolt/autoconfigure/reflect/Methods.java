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
package org.jwcarman.slack.bolt.autoconfigure.reflect;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

import org.jwcarman.slack.bolt.autoconfigure.SlackHandlerInvocationException;

import com.slack.api.methods.SlackApiException;

/** Utility methods for reflective method invocation. */
public class Methods {
  private Methods() {
    // Utility class
  }

  /**
   * Invokes the given method on the target bean and casts the result to the expected type. What the
   * method throws passes through unchanged when it is unchecked or one of the exceptions Bolt's own
   * handlers may throw.
   *
   * @param <R> the expected return type
   * @param responseType the expected return type class
   * @param bean the target object
   * @param method the method to invoke
   * @param args the method arguments
   * @return the method return value cast to the expected type
   * @throws IOException if the method throws it
   * @throws SlackApiException if the method throws it
   * @throws SlackHandlerInvocationException if the method throws any other checked exception, which
   *     is the cause, or cannot be called
   */
  public static <R> R invoke(Class<R> responseType, Object bean, Method method, Object[] args)
      throws IOException, SlackApiException {
    try {
      return responseType.cast(method.invoke(bean, args));
    } catch (InvocationTargetException e) {
      switch (e.getCause()) {
        case RuntimeException unchecked -> throw unchecked;
        case Error error -> throw error;
        case IOException io -> throw io;
        case SlackApiException slackApi -> throw slackApi;
        case null, default -> throw failure(method, e.getCause());
      }
    } catch (IllegalAccessException e) {
      throw failure(method, e);
    }
  }

  private static SlackHandlerInvocationException failure(Method method, Throwable cause) {
    return new SlackHandlerInvocationException(
        String.format("Method invocation failed for method %s.", method), cause);
  }
}
