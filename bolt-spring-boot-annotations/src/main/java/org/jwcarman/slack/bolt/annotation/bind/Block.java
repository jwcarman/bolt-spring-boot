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
package org.jwcarman.slack.bolt.annotation.bind;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Binds a parameter of a {@code @ViewSubmission} handler to one block of the modal.
 *
 * <p>An input block has one input. Its value is converted to the parameter's type, such as a {@code
 * String}, a number, an enum or a {@code LocalDate}. An actions block can have several inputs, and
 * fills a record: each component gets the input whose action ID is its name. For a record of the
 * whole modal, use {@link Form}.
 *
 * <p>On a component of a {@link Form} record, it names the block that has the component's input. If
 * the block has several, {@link ActionId} or the component's name says which.
 *
 * <p>An input the user left empty is {@code null}, an empty collection, or zero for a primitive.
 */
@Target({ElementType.PARAMETER, ElementType.FIELD, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface Block {
  /**
   * The block ID. It matches as written, in kebab case, in snake case, or ignoring case.
   *
   * @return the block ID, or empty string to use the name of the parameter or component
   */
  String value() default "";
}
