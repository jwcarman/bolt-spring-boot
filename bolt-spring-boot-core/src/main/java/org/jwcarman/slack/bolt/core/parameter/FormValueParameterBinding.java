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

import org.springframework.core.MethodParameter;
import org.springframework.core.convert.ConversionService;

/**
 * Binds one input of a submitted modal to a parameter, by name. It finds the input as {@link
 * FormParameterBinding} does for a component of a record.
 */
final class FormValueParameterBinding implements ParameterBinding {

  private final InputField field;

  FormValueParameterBinding(
      String name, MethodParameter parameter, ConversionService conversionService) {
    this.field = InputField.of(name, parameter, conversionService);
  }

  @Override
  public Object resolve(Object request, Object context) {
    var blocks = SubmittedInputs.of("Form", request);
    var input =
        SubmittedInputs.find(field, blocks)
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        SubmittedInputs.missing(field, blocks).getMessage()
                            + ". A parameter for anything else needs an annotation, such as"
                            + " @UserId."));
    return field.read(input);
  }
}
