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

import org.jwcarman.slack.bolt.annotation.bind.FunctionInput;
import org.springframework.core.MethodParameter;
import org.springframework.core.convert.ConversionService;

/** Fills a parameter with the inputs of a workflow function: all of them, or one. */
record FunctionInputResolver(ConversionService conversionService) implements InputResolver {

  @Override
  public Set<Class<? extends Annotation>> annotations() {
    return Set.of(FunctionInput.class);
  }

  @Override
  public Optional<ParameterBinding> resolve(MethodParameter parameter) {
    var type = parameter.getParameterType();
    var named = parameter.getParameterAnnotation(FunctionInput.class);
    if (type.isRecord() && named == null) {
      return Optional.of(FunctionInputField.all(type, conversionService));
    }
    if (!InputType.acceptsText(type, conversionService)) {
      return Optional.empty();
    }
    var name = named == null ? InputResolver.nameOf(parameter) : named.value();
    return Optional.of(FunctionInputField.one(name, parameter, conversionService));
  }
}
