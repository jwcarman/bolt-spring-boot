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

import org.jwcarman.slack.bolt.core.reflect.SlackName;
import org.springframework.core.MethodParameter;
import org.springframework.core.convert.ConversionService;

/**
 * Binds the only input of a block of a submitted modal to a parameter, such as a {@code String} or
 * an enum. Spring's {@link ConversionService} converts the value.
 */
public final class BlockValueParameterBinding implements ParameterBinding {

  private final SlackName blockName;
  private final InputField field;

  /**
   * Creates a new binding for the value of a block.
   *
   * @param blockName the block name to look up in the view state
   * @param parameter the parameter that gets the value
   * @param conversionService the conversion service for type coercion
   * @throws IllegalArgumentException if no input can become the parameter's type
   */
  public BlockValueParameterBinding(
      String blockName, MethodParameter parameter, ConversionService conversionService) {
    var type = parameter.getParameterType();
    if (!InputField.canBecome(type, conversionService)) {
      throw new IllegalArgumentException(
          String.format(
              "The @Block parameter of %s must be a record, or a type that Spring can convert a"
                  + " String to, and %s is neither.",
              parameter.getMethod(), type.getName()));
    }
    this.blockName = SlackName.of(blockName);
    this.field = InputField.of(blockName, parameter, conversionService);
  }

  @Override
  public Object resolve(Object request, Object context) {
    var inputs = SubmittedInputs.ofBlock(blockName, request);
    if (inputs.size() != 1) {
      throw new IllegalArgumentException(
          String.format(
              "Block '%s' has several inputs, so its @Block parameter must be a record: %s",
              blockName, inputs.keySet()));
    }
    return field.read(inputs.values().iterator().next());
  }
}
