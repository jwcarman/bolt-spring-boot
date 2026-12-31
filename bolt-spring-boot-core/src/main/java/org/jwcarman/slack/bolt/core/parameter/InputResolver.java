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
package org.jwcarman.slack.bolt.core.parameter;

import java.lang.annotation.Annotation;
import java.util.Optional;
import java.util.Set;

import org.springframework.core.MethodParameter;

/**
 * Finds the inputs for the parameters of one type of handler, which are whatever its users enter.
 */
interface InputResolver {

  /** For the handlers whose requests have no inputs. */
  InputResolver NONE =
      new InputResolver() {
        @Override
        public Set<Class<? extends Annotation>> annotations() {
          return Set.of();
        }

        @Override
        public Optional<ParameterBinding> resolve(MethodParameter parameter) {
          return Optional.empty();
        }
      };

  /** The annotations that say which input a parameter gets. It needs none of them. */
  Set<Class<? extends Annotation>> annotations();

  /** Finds the parameter's input, or nothing if an input cannot become its type. */
  Optional<ParameterBinding> resolve(MethodParameter parameter);

  /** The parameter's name, which is the input's as well. */
  static String nameOf(MethodParameter parameter) {
    if (!parameter.getParameter().isNamePresent()) {
      throw new IllegalArgumentException(
          String.format(
              "%s has a parameter without a name. Compile it with the -parameters flag.",
              parameter.getMethod()));
    }
    return parameter.getParameter().getName();
  }
}
