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
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.jwcarman.slack.bolt.core.reflect.Types;
import org.springframework.core.convert.ConversionService;

import com.slack.api.model.view.ViewState;

/**
 * Binds the inputs of a whole submitted modal to a Java record, whichever blocks they are in. A
 * component gets the only input of the block with its name, or else the input whose action ID is
 * its name.
 */
public final class FormParameterBinding implements ParameterBinding {

  private final Class<?> recordType;
  private final List<InputField> fields;

  /**
   * Creates a new form parameter binding. Precomputes field metadata from the record type.
   *
   * @param recordType the record class to bind to
   * @param conversionService the conversion service for type coercion
   * @throws IllegalArgumentException if the type is not a record
   */
  public FormParameterBinding(Class<?> recordType, ConversionService conversionService) {
    this.recordType = recordType;
    this.fields = InputField.of("Form", recordType, conversionService);
  }

  @Override
  public Object resolve(Object request, Object context) {
    var blocks = SubmittedInputs.of("Form", request);
    return Types.newRecord(
        recordType, fields.stream().map(field -> field.read(find(field, blocks))).toArray());
  }

  private static ViewState.Value find(
      InputField field, Map<String, Map<String, ViewState.Value>> blocks) {
    var input =
        field.blockName() == null
            ? findAnywhere(field, blocks)
            : InputField.resolveName(field.blockName(), blocks.keySet())
                .flatMap(blockId -> findInBlock(field, blocks.get(blockId)));
    return input.orElseThrow(
        () ->
            new IllegalArgumentException(
                String.format(
                    "No input for '%s'. The modal has these, by block ID: %s",
                    field.name(), actionIds(blocks))));
  }

  private static Optional<ViewState.Value> findInBlock(
      InputField field, Map<String, ViewState.Value> inputs) {
    return field.actionId() == null && inputs.size() == 1
        ? inputs.values().stream().findFirst()
        : field.findActionId(inputs.keySet()).map(inputs::get);
  }

  private static Optional<ViewState.Value> findAnywhere(
      InputField field, Map<String, Map<String, ViewState.Value>> blocks) {
    if (field.actionId() == null) {
      var only =
          InputField.resolveName(field.name(), blocks.keySet())
              .map(blocks::get)
              .filter(inputs -> inputs.size() == 1);
      if (only.isPresent()) {
        return findInBlock(field, only.get());
      }
    }
    var actionIds =
        blocks.values().stream()
            .flatMap(inputs -> inputs.keySet().stream())
            .collect(Collectors.toSet());
    return field.findActionId(actionIds).map(actionId -> theOne(field, actionId, blocks));
  }

  /** An action ID only has to be unique in its block. */
  private static ViewState.Value theOne(
      InputField field, String actionId, Map<String, Map<String, ViewState.Value>> blocks) {
    var inputs =
        blocks.values().stream()
            .filter(block -> block.containsKey(actionId))
            .map(block -> block.get(actionId))
            .toList();
    if (inputs.size() > 1) {
      throw new IllegalArgumentException(
          String.format(
              "Several blocks have an input '%s' for '%s'. Name the block with @Block: %s",
              actionId, field.name(), actionIds(blocks)));
    }
    return inputs.getFirst();
  }

  private static Map<String, List<String>> actionIds(
      Map<String, Map<String, ViewState.Value>> blocks) {
    return blocks.entrySet().stream()
        .collect(
            Collectors.toMap(Map.Entry::getKey, block -> List.copyOf(block.getValue().keySet())));
  }
}
