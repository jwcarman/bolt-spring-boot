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
package org.jwcarman.slack.bolt.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a method as a custom step of Slack's Workflow Builder, registered with {@link
 * com.slack.api.bolt.App#function(java.util.regex.Pattern,
 * com.slack.api.bolt.handler.BoltEventHandler)}. The app's manifest declares the function.
 *
 * <p>The method's parameters are the function's inputs, by name. A record gets all of them. The
 * method may also take the {@code FunctionExecutedEvent}, its {@code EventsApiPayload}, the {@code
 * EventContext} and parameters annotated from the {@code bind} package, except for the user and the
 * channel, which Slack does not send.
 *
 * <p>Slack gets its acknowledgement at once, and the method runs in the background. The record or
 * {@code Map} that it returns has the function's outputs. The step is complete when the method
 * returns, unless it {@linkplain #completesLater() completes later}. An exception fails the step.
 * Slack only gets the message of a {@code FunctionFailedException}.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Function {
  /**
   * The callback ID to handle. Give either this or a {@link #pattern()}.
   *
   * <p>{@code ${...}} property placeholders are resolved.
   *
   * @return the callback ID
   */
  String value() default "";

  /**
   * A regular expression for the callback IDs to handle, which has to match a callback ID as a
   * whole. A handler for the exact callback ID goes first. Two patterns that match the same one are
   * an error.
   *
   * <p>{@code ${...}} property placeholders are resolved before the result is compiled.
   *
   * @return the regular expression
   */
  String pattern() default "";

  /**
   * Whether the step goes on after the method returns, for example until someone clicks a button.
   * The application then has to end it with {@code complete} or {@code fail} of the {@code
   * Context}, or the workflow waits forever. The method returns {@code void}.
   *
   * @return whether the application completes the step itself
   */
  boolean completesLater() default false;
}
