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

import org.jwcarman.slack.bolt.core.reflect.Types;
import org.springframework.core.convert.ConversionService;

/**
 * Binds the inputs of a whole submitted modal to a Java record, whichever blocks they are in. A
 * component gets the only input of the block with its name, or else the input whose action ID is
 * its name.
 */
public final class FormParameterBinding implements ParameterBinding {

  private final Function<Object[], Object> factory;
  private final List<InputField> fields;

  /**
   * Creates a new form parameter binding. Precomputes field metadata from the record type.
   *
   * @param recordType the record class to bind to
   * @param conversionService the conversion service for type coercion
   * @throws IllegalArgumentException if the type is not a record
   */
  public FormParameterBinding(Class<?> recordType, ConversionService conversionService) {

    this.fields = InputField.of("Form", recordType, conversionService);
    this.factory = Types.recordFactory(recordType);
  }

  @Override
  public Object resolve(Object request, Object context) {
    var blocks = SubmittedInputs.of(request);
    return factory.apply(
        fields.stream()
            .map(
                field ->
                    field.read(
                        SubmittedInputs.find(field, blocks)
                            .orElseThrow(() -> SubmittedInputs.missing(field, blocks))))
            .toArray());
  }
}
