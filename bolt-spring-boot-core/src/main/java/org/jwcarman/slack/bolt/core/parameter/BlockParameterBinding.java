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

import java.util.List;
import java.util.function.Function;

import org.jwcarman.slack.bolt.core.reflect.SlackName;
import org.jwcarman.slack.bolt.core.reflect.Types;
import org.springframework.core.convert.ConversionService;

/**
 * Binds the inputs of one block of a submitted modal to a Java record. Uses convention-based name
 * matching (exact, kebab-case, snake_case, case-insensitive) and Spring's {@link ConversionService}
 * for type coercion.
 *
 * <p>The record and what each component looks for are worked out at startup. Which blocks and
 * inputs a modal has, and what kind they are, is only known from a submission.
 */
public final class BlockParameterBinding implements ParameterBinding {

  private final SlackName blockName;
  private final Function<Object[], Object> factory;
  private final List<InputField> fields;

  /**
   * Creates a new block parameter binding. Precomputes field metadata from the record type.
   *
   * @param blockName the block name to look up in the view state
   * @param recordType the record class to bind to
   * @param conversionService the conversion service for type coercion
   * @throws IllegalArgumentException if the type is not a record, or names other blocks
   */
  public BlockParameterBinding(
      String blockName, Class<?> recordType, ConversionService conversionService) {
    this.blockName = SlackName.of(blockName);
    this.fields = InputField.of("Block", recordType, conversionService);
    this.factory = Types.recordFactory(recordType);
    if (fields.stream().anyMatch(field -> field.blockName() != null)) {
      throw new IllegalArgumentException(
          String.format(
              "%s has a component with @Block, but a @Block parameter reads a single block."
                  + " Use @Form.",
              recordType.getName()));
    }
  }

  @Override
  public Object resolve(Object request, Object context) {
    var inputs = SubmittedInputs.ofBlock(blockName, request);
    var arguments =
        fields.stream()
            .map(
                field ->
                    field.read(
                        field
                            .findActionId(inputs.keySet())
                            .map(inputs::get)
                            .orElseThrow(() -> notFound(field))))
            .toArray();
    return factory.apply(arguments);
  }

  private IllegalArgumentException notFound(InputField field) {
    return new IllegalArgumentException(
        field.actionId() == null
            ? "Field '" + field.name() + "' not found in block '" + blockName + "'"
            : "Action ID '" + field.actionId() + "' not found in block '" + blockName + "'");
  }
}
