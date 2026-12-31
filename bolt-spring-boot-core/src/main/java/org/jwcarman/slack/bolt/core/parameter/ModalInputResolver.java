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

import org.jwcarman.slack.bolt.annotation.bind.Block;
import org.jwcarman.slack.bolt.annotation.bind.Form;
import org.springframework.core.MethodParameter;
import org.springframework.core.convert.ConversionService;

/** Fills a parameter with what the user entered in a modal: all of it, one block or one input. */
record ModalInputResolver(ConversionService conversionService) implements InputResolver {

  @Override
  public Set<Class<? extends Annotation>> annotations() {
    return Set.of(Form.class, Block.class);
  }

  @Override
  public Optional<ParameterBinding> resolve(MethodParameter parameter) {
    var type = parameter.getParameterType();
    var block = parameter.getParameterAnnotation(Block.class);
    if (block != null) {
      return Optional.of(block(block, parameter));
    }
    if (type.isRecord() || parameter.hasParameterAnnotation(Form.class)) {
      return Optional.of(new FormParameterBinding(type, conversionService));
    }
    return InputField.canBecome(type, conversionService)
        ? Optional.of(
            new FormValueParameterBinding(
                InputResolver.nameOf(parameter), parameter, conversionService))
        : Optional.empty();
  }

  private ParameterBinding block(Block block, MethodParameter parameter) {
    var name = block.value().isEmpty() ? InputResolver.nameOf(parameter) : block.value();
    return parameter.getParameterType().isRecord()
        ? new BlockParameterBinding(name, parameter.getParameterType(), conversionService)
        : new BlockValueParameterBinding(name, parameter, conversionService);
  }
}
