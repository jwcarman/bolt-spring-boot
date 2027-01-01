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
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.jwcarman.slack.bolt.annotation.AttachmentAction;
import org.jwcarman.slack.bolt.annotation.BlockAction;
import org.jwcarman.slack.bolt.annotation.BlockSuggestion;
import org.jwcarman.slack.bolt.annotation.DialogCancellation;
import org.jwcarman.slack.bolt.annotation.DialogSubmission;
import org.jwcarman.slack.bolt.annotation.DialogSuggestion;
import org.jwcarman.slack.bolt.annotation.Event;
import org.jwcarman.slack.bolt.annotation.Function;
import org.jwcarman.slack.bolt.annotation.GlobalShortcut;
import org.jwcarman.slack.bolt.annotation.Message;
import org.jwcarman.slack.bolt.annotation.MessageShortcut;
import org.jwcarman.slack.bolt.annotation.SlackController;
import org.jwcarman.slack.bolt.annotation.SlashCommand;
import org.jwcarman.slack.bolt.annotation.ViewClosed;
import org.jwcarman.slack.bolt.annotation.ViewSubmission;
import org.jwcarman.slack.bolt.annotation.bind.FunctionInput;
import org.jwcarman.slack.bolt.core.reflect.SlackName;
import org.springframework.aop.framework.AopProxyUtils;
import org.springframework.context.ApplicationContext;
import org.springframework.core.MethodIntrospector;
import org.springframework.core.MethodParameter;
import org.springframework.core.annotation.AnnotatedMethod;
import org.springframework.core.annotation.MergedAnnotation;
import org.springframework.core.annotation.MergedAnnotations;
import org.springframework.core.annotation.MergedAnnotations.SearchStrategy;
import org.springframework.util.ReflectionUtils;
import org.springframework.util.StringUtils;

import com.slack.api.app_backend.events.payload.EventsApiPayload;
import com.slack.api.bolt.context.builtin.EventContext;
import com.slack.api.model.event.FunctionExecutedEvent;

/** Compares a manifest with the annotated methods of an application. */
final class ManifestCheck {

  /** Bolt handles these if the application turns on its handlers for revoked tokens. */
  private static final Set<String> HANDLED_BY_BOLT = Set.of("app_uninstalled", "tokens_revoked");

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

  /** What a function's parameter can be without an annotation, other than an input. */
  private static final List<Class<?>> REQUESTS =
      List.of(EventsApiPayload.class, EventContext.class, FunctionExecutedEvent.class);

  private static final String BIND_PACKAGE = FunctionInput.class.getPackageName();
  private static final String MESSAGE = "message";

  /** A method and its annotation. */
  private record Handler(Method method, MergedAnnotation<?> annotation) {

    private String where() {
      return method.getDeclaringClass().getSimpleName() + "." + method.getName();
    }
  }

  /** A method that handles one ID, or the IDs that match a pattern. */
  private record IdHandler(Method method, String where, String value, String pattern) {

    private boolean handles(String id) {
      return pattern.isEmpty() ? value.equals(id) : Pattern.matches(pattern, id);
    }

    private String describe() {
      return pattern.isEmpty() ? value : "the pattern " + pattern;
    }
  }

  private final SlackManifest manifest;
  private final ApplicationContext context;
  private final List<Class<?>> controllers = new ArrayList<>();
  private final List<String> problems = new ArrayList<>();

  ManifestCheck(SlackManifest manifest, ApplicationContext context) {
    this.manifest = manifest;
    this.context = context;
    context
        .getBeansWithAnnotation(SlackController.class)
        .values()
        .forEach(bean -> controllers.add(AopProxyUtils.ultimateTargetClass(bean)));
  }

  List<String> problems() {
    checkIds("slash command", SlashCommand.class, manifest.commands());
    checkIds("global shortcut", GlobalShortcut.class, manifest.shortcuts("global"));
    checkIds("message shortcut", MessageShortcut.class, manifest.shortcuts(MESSAGE));
    checkEvents();
    checkFunctions();
    checkInteractivity();
    checkSocketMode();
    return List.copyOf(problems);
  }

  private List<IdHandler> checkIds(
      String what, Class<? extends Annotation> annotationType, Set<String> declared) {
    var handlers = handlers(annotationType).stream().map(this::withId).toList();
    for (var handler : handlers) {
      if (declared.stream().noneMatch(handler::handles)) {
        report("No %s in the manifest for %s (%s)", what, handler.describe(), handler.where());
      }
    }
    for (var id : new TreeSet<>(declared)) {
      if (handlers.stream().noneMatch(handler -> handler.handles(id))) {
        reportUnhandled(what, id);
      }
    }
    return handlers;
  }

  private IdHandler withId(Handler handler) {
    return new IdHandler(
        handler.method(),
        handler.where(),
        resolve(handler.annotation().getString("value")),
        resolve(handler.annotation().getString("pattern")));
  }

  private String resolve(String value) {
    return context.getEnvironment().resolveRequiredPlaceholders(value);
  }

  private void checkEvents() {
    var handled = new TreeMap<String, String>();
    handlers(Event.class).forEach(handler -> handled.put(eventType(handler), handler.where()));
    handlers(Message.class).forEach(handler -> handled.put(MESSAGE, handler.where()));
    handlers(Function.class)
        .forEach(handler -> handled.put(FunctionExecutedEvent.TYPE_NAME, handler.where()));

    var subscribed = new TreeSet<>(manifest.events());
    handled.forEach(
        (type, where) -> {
          if (subscribed.stream().map(ManifestCheck::typeOf).noneMatch(type::equals)) {
            report(
                "settings.event_subscriptions.bot_events needs %s (%s)",
                MESSAGE.equals(type)
                    ? "message.channels, message.groups, message.im or message.mpim"
                    : type,
                where);
          }
        });
    for (var event : subscribed) {
      if (!HANDLED_BY_BOLT.contains(event) && !handled.containsKey(typeOf(event))) {
        reportUnhandled("event", event);
      }
    }
  }

  /** Bolt finds an event's type the same way. */
  private static String eventType(Handler handler) {
    var field = ReflectionUtils.findField(handler.annotation().getClass("value"), "TYPE_NAME");
    return String.valueOf(ReflectionUtils.getField(Objects.requireNonNull(field), null));
  }

  /** The manifest says where messages come from, such as {@code message.im}; the event does not. */
  private static String typeOf(String subscription) {
    return subscription.startsWith(MESSAGE + ".") ? MESSAGE : subscription;
  }

  private void checkFunctions() {
    var functions = manifest.functions();
    functions.values().stream().flatMap(ManifestFunction::problems).forEach(problems::add);
    var handlers = checkIds("function", Function.class, functions.keySet());
    if (!handlers.isEmpty()) {
      checkSetting("org_deploy_enabled", "true", "for functions");
      checkSetting("function_runtime", "remote", "for functions");
    }
    for (var function : functions.values()) {
      for (var handler : handlers) {
        if (handler.handles(function.id())) {
          checkParameters(function, handler);
        }
      }
    }
  }

  private void checkParameters(ManifestFunction function, IdHandler handler) {
    var inputs = function.names(ManifestFunction.INPUTS);
    inputsOf(handler.method())
        .filter(input -> input.findIn(inputs).isEmpty())
        .forEach(
            input ->
                report(
                    "functions.%s has no input for %s (%s), only %s",
                    function.id(), input, handler.where(), new TreeSet<>(inputs)));

    if (handler.method().getReturnType().isRecord()) {
      var outputs = function.names(ManifestFunction.OUTPUTS);
      var missing = new TreeSet<>(function.requiredOutputs());
      for (var component : handler.method().getReturnType().getRecordComponents()) {
        SlackName.of(component.getName())
            .findIn(outputs)
            .ifPresentOrElse(
                missing::remove,
                () ->
                    report(
                        "functions.%s has no output for %s (%s), only %s",
                        function.id(),
                        component.getName(),
                        handler.where(),
                        new TreeSet<>(outputs)));
      }
      missing.forEach(
          output ->
              report(
                  "functions.%s requires the output %s, which %s does not return",
                  function.id(), output, handler.where()));
    }
  }

  private static Stream<SlackName> inputsOf(Method method) {
    return Arrays.stream(new AnnotatedMethod(method).getMethodParameters())
        .flatMap(ManifestCheck::inputsOf);
  }

  private static Stream<SlackName> inputsOf(MethodParameter parameter) {
    var named = parameter.getParameterAnnotation(FunctionInput.class);
    if (named != null) {
      return Stream.of(exactly(named));
    }
    var type = parameter.getParameterType();
    if (REQUESTS.stream().anyMatch(type::isAssignableFrom) || isOtherValue(parameter)) {
      return Stream.empty();
    }
    return type.isRecord()
        ? Arrays.stream(type.getRecordComponents()).map(ManifestCheck::inputOf)
        : Stream.of(SlackName.of(parameter.getParameter().getName()));
  }

  private static SlackName inputOf(RecordComponent component) {
    return Optional.ofNullable(component.getAnnotation(FunctionInput.class))
        .map(ManifestCheck::exactly)
        .orElseGet(() -> SlackName.of(component.getName()));
  }

  private static SlackName exactly(FunctionInput input) {
    return new SlackName(input.value(), List.of(input.value()));
  }

  /** Whether an annotation such as {@code @UserId} asks for something that is not an input. */
  private static boolean isOtherValue(MethodParameter parameter) {
    return Arrays.stream(parameter.getParameterAnnotations())
        .anyMatch(annotation -> BIND_PACKAGE.equals(annotation.annotationType().getPackageName()));
  }

  private void checkInteractivity() {
    if (!manifest.isInteractive()) {
      INTERACTIONS.stream()
          .flatMap(type -> handlers(type).stream())
          .findFirst()
          .ifPresent(
              handler ->
                  report("settings.interactivity.is_enabled has to be true (%s)", handler.where()));
    }
  }

  private void checkSocketMode() {
    var socketMode = StringUtils.hasText(context.getEnvironment().getProperty("slack.app-token"));
    checkSetting(
        "socket_mode_enabled",
        String.valueOf(socketMode),
        socketMode ? "with slack.app-token" : "without slack.app-token");
  }

  private void checkSetting(String name, String expected, String reason) {
    if (!expected.equals(manifest.setting(name))) {
      report("settings.%s has to be %s %s", name, expected, reason);
    }
  }

  private List<Handler> handlers(Class<? extends Annotation> annotationType) {
    return controllers.stream()
        .map(controller -> annotated(controller, annotationType))
        .flatMap(methods -> methods.entrySet().stream())
        .map(entry -> new Handler(entry.getKey(), entry.getValue()))
        .sorted(Comparator.comparing(Handler::where))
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

  private void reportUnhandled(String what, String id) {
    if (!manifest.isHandledElsewhere(id)) {
      report("No handler for the %s %s", what, id);
    }
  }

  private void report(String format, Object... arguments) {
    problems.add(String.format(format, arguments));
  }
}
