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

import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.jwcarman.slack.bolt.annotation.bind.ActionId;
import org.jwcarman.slack.bolt.annotation.bind.Block;
import org.jwcarman.slack.bolt.core.reflect.SlackName;
import org.springframework.core.MethodParameter;
import org.springframework.core.convert.ConversionService;

import com.slack.api.model.block.RichTextBlock;
import com.slack.api.model.view.ViewState;

/**
 * A component of a record, or a parameter, that a modal's input fills. Reads an input's value and
 * converts it to the component's type.
 *
 * @param name the component's name
 * @param blockName the block that {@link Block} names, or {@code null} without one
 * @param actionId the value of {@link ActionId}, or {@code null}
 */
record InputField(SlackName name, SlackName blockName, String actionId, InputType type) {

  /** The components of the record that a parameter with the annotation asks for. */
  static List<InputField> of(
      String annotation, Class<?> recordType, ConversionService conversionService) {
    if (!recordType.isRecord()) {
      throw new IllegalArgumentException(
          String.format(
              "A @%s parameter must be a record, and %s is not.",
              annotation, recordType.getName()));
    }
    return Arrays.stream(recordType.getRecordComponents())
        .map(component -> of(component, conversionService))
        .toList();
  }

  private static InputField of(RecordComponent component, ConversionService conversionService) {
    var block = component.getAnnotation(Block.class);
    var action = component.getAnnotation(ActionId.class);
    return new InputField(
        SlackName.of(component.getName()),
        block == null ? null : SlackName.of(blockName(block, component.getName())),
        action == null ? null : action.value(),
        InputType.of(component, conversionService));
  }

  /** Whether an input's value can become this type. */
  static boolean canBecome(Class<?> type, ConversionService conversionService) {
    return RichTextBlock.class.equals(type) || InputType.acceptsText(type, conversionService);
  }

  /** A parameter that a single input fills. */
  static InputField of(
      String name, MethodParameter parameter, ConversionService conversionService) {
    return new InputField(
        SlackName.of(name), null, null, InputType.of(parameter, conversionService));
  }

  /** The block that the annotation on a component with this name means. */
  private static String blockName(Block block, String name) {
    return block.value().isEmpty() ? name : block.value();
  }

  /** The action ID among these that this component means. */
  Optional<String> findActionId(Set<String> candidates) {
    return actionId == null
        ? name.findIn(candidates)
        : Optional.of(actionId).filter(candidates::contains);
  }

  /** What the user entered, as the component's type. */
  Object read(ViewState.Value value) {
    return type.convert(extractValue(value));
  }

  /** Reads what the user entered: {@code null} or an empty list when they left the input empty. */
  private Object extractValue(ViewState.Value value) {
    return switch (value.getType()) {
      case "plain_text_input", "url_text_input", "email_text_input", "number_input" ->
          value.getValue();
      case "datepicker" -> type.date(value.getSelectedDate());
      case "timepicker" -> type.time(value.getSelectedTime());
      case "datetimepicker" -> type.dateTime(value.getSelectedDateTime());
      case "static_select", "external_select", "radio_buttons" ->
          Optional.ofNullable(value.getSelectedOption())
              .map(ViewState.SelectedOption::getValue)
              .orElse(null);
      case "multi_static_select", "multi_external_select", "checkboxes" ->
          orEmpty(value.getSelectedOptions()).stream()
              .map(ViewState.SelectedOption::getValue)
              .toList();
      case "users_select" -> value.getSelectedUser();
      case "multi_users_select" -> orEmpty(value.getSelectedUsers());
      case "conversations_select" -> value.getSelectedConversation();
      case "multi_conversations_select" -> orEmpty(value.getSelectedConversations());
      case "channels_select" -> value.getSelectedChannel();
      case "multi_channels_select" -> orEmpty(value.getSelectedChannels());
      case "rich_text_input" -> value.getRichTextValue();
      case "file_input" -> orEmpty(value.getFiles());
      default -> throw new IllegalArgumentException("Unknown input type: " + value.getType());
    };
  }

  private static <T> List<T> orEmpty(List<T> values) {
    return values == null ? List.of() : values;
  }
}
