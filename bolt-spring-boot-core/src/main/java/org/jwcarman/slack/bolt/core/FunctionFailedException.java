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
package org.jwcarman.slack.bolt.core;

/**
 * Fails the step of a workflow with a message that Slack gets as the reason. A {@code @Function}
 * method throws it to explain a failure to the people who use the workflow. The message of any
 * other exception is only logged, since it may hold details that are not meant for them.
 */
public class FunctionFailedException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  /**
   * Creates the exception.
   *
   * @param message the reason, for the people who use the workflow
   */
  public FunctionFailedException(String message) {
    super(message);
  }

  /**
   * Creates the exception with a cause, which is only logged.
   *
   * @param message the reason, for the people who use the workflow
   * @param cause the cause
   */
  public FunctionFailedException(String message, Throwable cause) {
    super(message, cause);
  }
}
