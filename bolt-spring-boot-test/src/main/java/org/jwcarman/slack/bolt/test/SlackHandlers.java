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
package org.jwcarman.slack.bolt.test;

import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.regex.Pattern;

import org.jwcarman.slack.bolt.annotation.AttachmentAction;
import org.jwcarman.slack.bolt.annotation.BlockAction;
import org.jwcarman.slack.bolt.annotation.BlockSuggestion;
import org.jwcarman.slack.bolt.annotation.DialogCancellation;
import org.jwcarman.slack.bolt.annotation.DialogSubmission;
import org.jwcarman.slack.bolt.annotation.DialogSuggestion;
import org.jwcarman.slack.bolt.annotation.Event;
import org.jwcarman.slack.bolt.annotation.GlobalShortcut;
import org.jwcarman.slack.bolt.annotation.Message;
import org.jwcarman.slack.bolt.annotation.MessageShortcut;
import org.jwcarman.slack.bolt.annotation.SlackController;
import org.jwcarman.slack.bolt.annotation.ViewClosed;
import org.jwcarman.slack.bolt.annotation.ViewSubmission;
import org.springframework.aop.framework.AopProxyUtils;
import org.springframework.context.ApplicationContext;
import org.springframework.core.MethodIntrospector;
import org.springframework.core.annotation.MergedAnnotation;
import org.springframework.core.annotation.MergedAnnotations;
import org.springframework.core.annotation.MergedAnnotations.SearchStrategy;
import org.springframework.util.ReflectionUtils;

/** The annotated methods of an application. */
final class SlackHandlers {

  static final String MESSAGE = "message";

  private static final List<Class<? extends Annotation>> INTERACTIONS =
      List.of(
          BlockAction.class,
          BlockSuggestion.class,
          ViewSubmission.class,
          ViewClosed.class,
          GlobalShortcut.class,
          MessageShortcut.class,
          DialogSubmission.class,
          DialogSuggestion.class,
          DialogCancellation.class,
          AttachmentAction.class);

  /** A method that handles one ID, or the IDs that match a pattern. */
  record IdHandler(Method method, String value, String pattern) {

    boolean handles(String id) {
      return hasPattern() ? Pattern.matches(pattern, id) : value.equals(id);
    }

    boolean hasPattern() {
      return !pattern.isEmpty();
    }

    String id() {
      return hasPattern() ? "the pattern " + pattern : value;
    }

    String where() {
      return SlackHandlers.where(method);
    }
  }

  private record Handler(Method method, MergedAnnotation<?> annotation) {

    /** Bolt finds an event's type the same way. */
    private String eventType() {
      var field = ReflectionUtils.findField(annotation.getClass("value"), "TYPE_NAME");
      return String.valueOf(ReflectionUtils.getField(Objects.requireNonNull(field), null));
    }
  }

  private final ApplicationContext context;
  private final List<Class<?>> controllers = new ArrayList<>();

  SlackHandlers(ApplicationContext context) {
    this.context = context;
    context
        .getBeansWithAnnotation(SlackController.class)
        .values()
        .forEach(bean -> controllers.add(AopProxyUtils.ultimateTargetClass(bean)));
  }

  /** Handlers for commands, shortcuts or functions. */
  List<IdHandler> withIds(Class<? extends Annotation> annotationType) {
    return annotated(annotationType).stream()
        .map(
            handler ->
                new IdHandler(
                    handler.method(),
                    resolve(handler.annotation().getString("value")),
                    resolve(handler.annotation().getString("pattern"))))
        .toList();
  }

  /** The types of the events that have a handler, each with its method. */
  Map<String, String> events() {
    var events = new TreeMap<String, String>();
    annotated(Event.class)
        .forEach(handler -> events.put(handler.eventType(), where(handler.method())));
    annotated(Message.class).forEach(handler -> events.put(MESSAGE, where(handler.method())));
    return events;
  }

  /** A method that needs interactivity. */
  Optional<String> interaction() {
    return INTERACTIONS.stream()
        .flatMap(type -> annotated(type).stream())
        .map(Handler::method)
        .map(SlackHandlers::where)
        .findFirst();
  }

  /** Whether a method offers the options of a menu. */
  boolean hasSuggestions() {
    return !annotated(BlockSuggestion.class).isEmpty()
        || !annotated(DialogSuggestion.class).isEmpty();
  }

  private String resolve(String value) {
    return context.getEnvironment().resolveRequiredPlaceholders(value);
  }

  private static String where(Method method) {
    return method.getDeclaringClass().getSimpleName() + "." + method.getName();
  }

  private List<Handler> annotated(Class<? extends Annotation> annotationType) {
    return controllers.stream()
        .map(controller -> annotated(controller, annotationType))
        .flatMap(methods -> methods.entrySet().stream())
        .map(entry -> new Handler(entry.getKey(), entry.getValue()))
        .sorted(Comparator.comparing(handler -> where(handler.method())))
        .toList();
  }

  private static Map<Method, MergedAnnotation<?>> annotated(
      Class<?> controller, Class<? extends Annotation> annotationType) {
    return MethodIntrospector.selectMethods(
        controller,
        (MethodIntrospector.MetadataLookup<MergedAnnotation<?>>)
            method ->
                Optional.of(
                        MergedAnnotations.from(method, SearchStrategy.TYPE_HIERARCHY)
                            .get(annotationType))
                    .filter(MergedAnnotation::isPresent)
                    .orElse(null));
  }
}
