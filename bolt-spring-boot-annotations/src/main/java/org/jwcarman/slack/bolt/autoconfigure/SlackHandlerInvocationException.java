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
package org.jwcarman.slack.bolt.autoconfigure;

import java.io.Serial;

/**
 * Thrown when a Slack handler method cannot be invoked via reflection. This wraps {@link
 * IllegalAccessException} and {@link java.lang.reflect.InvocationTargetException} that occur during
 * handler dispatch.
 */
public class SlackHandlerInvocationException extends RuntimeException {

  @Serial private static final long serialVersionUID = 1L;

  /**
   * Creates a new exception with the given message and cause.
   *
   * @param message the detail message
   * @param cause the underlying cause
   */
  public SlackHandlerInvocationException(String message, Throwable cause) {
    super(message, cause);
  }
}
