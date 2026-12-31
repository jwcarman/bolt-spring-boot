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
import java.lang.reflect.RecordComponent;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.jwcarman.slack.bolt.annotation.bind.ActionId;
import org.jwcarman.slack.bolt.annotation.bind.Block;
import org.jwcarman.slack.bolt.core.reflect.Types;
import org.springframework.core.MethodParameter;
import org.springframework.core.ResolvableType;
import org.springframework.core.convert.ConversionService;
import org.springframework.core.convert.TypeDescriptor;
import org.springframework.util.ClassUtils;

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
record InputField(
    InputName name,
    InputName blockName,
    String actionId,
    Class<?> targetType,
    TypeDescriptor targetDescriptor,
    ConversionService conversionService) {

  /** Slack's own types, and those that need no conversion service. */
  private static final Set<Class<?>> KNOWN_TYPES =
      Set.of(LocalDate.class, LocalTime.class, Instant.class, RichTextBlock.class);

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
        InputName.of(component.getName()),
        block == null ? null : InputName.of(blockName(block, component.getName())),
        action == null ? null : action.value(),
        component.getType(),
        descriptor(
            ResolvableType.forType(component.getGenericType()),
            component.getType(),
            component.getAnnotations()),
        conversionService);
  }

  /** Whether an input's value can become this type. */
  static boolean canBecome(Class<?> type, ConversionService conversionService) {
    return KNOWN_TYPES.contains(type) || conversionService.canConvert(String.class, type);
  }

  /** A parameter that a single input fills. */
  static InputField of(
      String name, MethodParameter parameter, ConversionService conversionService) {
    return new InputField(
        InputName.of(name),
        null,
        null,
        parameter.getParameterType(),
        descriptor(
            ResolvableType.forMethodParameter(parameter),
            parameter.getParameterType(),
            parameter.getParameterAnnotations()),
        conversionService);
  }

  /** Naming the element type of a List makes the conversion service convert the elements too. */
  private static TypeDescriptor descriptor(
      ResolvableType type, Class<?> rawType, Annotation[] annotations) {
    return new TypeDescriptor(type, ClassUtils.resolvePrimitiveIfNecessary(rawType), annotations);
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
    return convert(extractValue(value));
  }

  private Object convert(Object rawValue) {
    var converted =
        conversionService.convert(rawValue, TypeDescriptor.forObject(rawValue), targetDescriptor);
    return converted == null ? Types.nullValue(targetType) : converted;
  }

  /** Reads what the user entered: {@code null} or an empty list when they left the input empty. */
  private Object extractValue(ViewState.Value value) {
    return switch (value.getType()) {
      case "plain_text_input", "url_text_input", "email_text_input", "number_input" ->
          value.getValue();
      case "datepicker" -> date(value.getSelectedDate());
      case "timepicker" -> time(value.getSelectedTime());
      case "datetimepicker" -> dateTime(value.getSelectedDateTime());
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

  // Slack's dates and times are always ISO. A conversion service may expect the locale's format.

  private Object date(String date) {
    return date != null && LocalDate.class.equals(targetType) ? LocalDate.parse(date) : date;
  }

  private Object time(String time) {
    return time != null && LocalTime.class.equals(targetType) ? LocalTime.parse(time) : time;
  }

  /** Slack sends seconds, where Spring's own conversion to an {@link Instant} takes millis. */
  private Object dateTime(Integer seconds) {
    return seconds != null && Instant.class.equals(targetType)
        ? Instant.ofEpochSecond(seconds)
        : seconds;
  }

  private static <T> List<T> orEmpty(List<T> values) {
    return values == null ? List.of() : values;
  }
}
