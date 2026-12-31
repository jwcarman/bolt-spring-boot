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
 * Marks a method as a Slack view submission handler, registered with {@link
 * com.slack.api.bolt.App#viewSubmission(String,
 * com.slack.api.bolt.handler.builtin.ViewSubmissionHandler)}.
 *
 * <p>The method may take a {@code ViewSubmissionRequest}, a {@code ViewSubmissionContext} and
 * parameters annotated from the {@code bind} package, in any order, and return {@code void}, a
 * {@code Response} or an object to send as JSON.
 *
 * <p>A record without an annotation gets all inputs of the modal, as {@link
 * org.jwcarman.slack.bolt.annotation.bind.Form} describes. Any other parameter without one gets the
 * input with its name.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface ViewSubmission {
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
}
