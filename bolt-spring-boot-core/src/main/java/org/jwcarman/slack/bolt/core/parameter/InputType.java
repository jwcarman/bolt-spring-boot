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
import java.util.List;
import java.util.Set;

import org.jwcarman.slack.bolt.core.reflect.Types;
import org.springframework.core.MethodParameter;
import org.springframework.core.ResolvableType;
import org.springframework.core.convert.ConversionService;
import org.springframework.core.convert.TypeDescriptor;
import org.springframework.util.ClassUtils;

/** The type of a parameter or a record's component, and how an input becomes a value of it. */
record InputType(Class<?> target, TypeDescriptor descriptor, ConversionService conversionService) {

  /**
   * Slack's dates and times are always ISO. A conversion service may expect the locale's format.
   */
  private static final Set<Class<?>> DATES_AND_TIMES =
      Set.of(LocalDate.class, LocalTime.class, Instant.class);

  static InputType of(RecordComponent component, ConversionService conversionService) {
    return of(
        ResolvableType.forType(component.getGenericType()),
        component.getType(),
        component.getAnnotations(),
        conversionService);
  }

  static InputType of(MethodParameter parameter, ConversionService conversionService) {
    return of(
        ResolvableType.forMethodParameter(parameter),
        parameter.getParameterType(),
        parameter.getParameterAnnotations(),
        conversionService);
  }

  /** Naming the element type of a List makes the conversion service convert the elements too. */
  private static InputType of(
      ResolvableType type,
      Class<?> rawType,
      Annotation[] annotations,
      ConversionService conversionService) {
    return new InputType(
        rawType,
        new TypeDescriptor(type, ClassUtils.resolvePrimitiveIfNecessary(rawType), annotations),
        conversionService);
  }

  /** Whether an input that is text can become this type. */
  static boolean acceptsText(Class<?> type, ConversionService conversionService) {
    return DATES_AND_TIMES.contains(type) || conversionService.canConvert(String.class, type);
  }

  Object convert(Object rawValue) {
    var converted =
        conversionService.convert(rawValue, TypeDescriptor.forObject(rawValue), descriptor);
    return converted == null ? Types.nullValue(target) : converted;
  }

  Object date(String date) {
    return date != null && LocalDate.class.equals(target) ? LocalDate.parse(date) : date;
  }

  Object time(String time) {
    return time != null && LocalTime.class.equals(target) ? LocalTime.parse(time) : time;
  }

  /** Slack sends seconds, where Spring's own conversion to an {@link Instant} takes millis. */
  Object dateTime(Integer seconds) {
    return seconds != null && Instant.class.equals(target)
        ? Instant.ofEpochSecond(seconds)
        : seconds;
  }

  /** Any of these, from an input that is always text. */
  Object text(String text) {
    return text(text, target);
  }

  /** The same for each element of a list. */
  List<Object> texts(List<String> texts) {
    var element = descriptor.getElementTypeDescriptor();
    var type = element == null ? String.class : element.getType();
    return texts.stream().map(text -> text(text, type)).toList();
  }

  private static Object text(String text, Class<?> type) {
    if (LocalDate.class.equals(type)) {
      return LocalDate.parse(text);
    }
    if (LocalTime.class.equals(type)) {
      return LocalTime.parse(text);
    }
    return Instant.class.equals(type) ? Instant.ofEpochSecond(Long.parseLong(text)) : text;
  }
}
