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
package org.jwcarman.slack.bolt.core.registrar;

import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.regex.Pattern;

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
import org.jwcarman.slack.bolt.core.SlackAppCustomizer;
import org.jwcarman.slack.bolt.core.method.MethodBinding;
import org.jwcarman.slack.bolt.core.method.MethodBindingFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.aop.framework.AopProxyUtils;
import org.springframework.context.ApplicationContext;
import org.springframework.core.MethodIntrospector;
import org.springframework.core.annotation.AnnotatedElementUtils;

import com.slack.api.bolt.App;
import com.slack.api.bolt.context.Context;
import com.slack.api.bolt.context.builtin.ActionContext;
import com.slack.api.bolt.context.builtin.AttachmentActionContext;
import com.slack.api.bolt.context.builtin.BlockSuggestionContext;
import com.slack.api.bolt.context.builtin.DefaultContext;
import com.slack.api.bolt.context.builtin.DialogCancellationContext;
import com.slack.api.bolt.context.builtin.DialogSubmissionContext;
import com.slack.api.bolt.context.builtin.DialogSuggestionContext;
import com.slack.api.bolt.context.builtin.GlobalShortcutContext;
import com.slack.api.bolt.context.builtin.MessageShortcutContext;
import com.slack.api.bolt.context.builtin.SlashCommandContext;
import com.slack.api.bolt.context.builtin.ViewSubmissionContext;
import com.slack.api.bolt.request.builtin.AttachmentActionRequest;
import com.slack.api.bolt.request.builtin.BlockActionRequest;
import com.slack.api.bolt.request.builtin.BlockSuggestionRequest;
import com.slack.api.bolt.request.builtin.DialogCancellationRequest;
import com.slack.api.bolt.request.builtin.DialogSubmissionRequest;
import com.slack.api.bolt.request.builtin.DialogSuggestionRequest;
import com.slack.api.bolt.request.builtin.GlobalShortcutRequest;
import com.slack.api.bolt.request.builtin.MessageShortcutRequest;
import com.slack.api.bolt.request.builtin.SlashCommandRequest;
import com.slack.api.bolt.request.builtin.ViewClosedRequest;
import com.slack.api.bolt.request.builtin.ViewSubmissionRequest;
import com.slack.api.model.event.MessageEvent;

/**
 * Scans for {@link SlackController}-annotated beans and registers their handler methods with the
 * Bolt {@link App}. {@code ${...}} placeholders in the annotations' values are resolved against the
 * application's properties.
 */
public class AnnotationDrivenAppCustomizer implements SlackAppCustomizer {

  private static final Logger log = LoggerFactory.getLogger(AnnotationDrivenAppCustomizer.class);

  private final ApplicationContext applicationContext;
  private final MethodBindingFactory methodBindingFactory;
  private final Executor functionExecutor;

  /**
   * Creates a new customizer that scans for annotated handler methods.
   *
   * @param applicationContext the Spring application context to scan for beans
   * @param methodBindingFactory the factory used to create method bindings
   * @param functionExecutor runs the workflow functions
   */
  public AnnotationDrivenAppCustomizer(
      ApplicationContext applicationContext,
      MethodBindingFactory methodBindingFactory,
      Executor functionExecutor) {
    this.applicationContext = applicationContext;
    this.methodBindingFactory = methodBindingFactory;
    this.functionExecutor = functionExecutor;
  }

  @Override
  public void customize(App app) {
    var controllers =
        applicationContext.getBeansWithAnnotation(SlackController.class).values().stream()
            .map(Controller::of)
            .toList();
    var registrar = new Registrar(controllers);

    // Bolt offers a message to its handlers in registration order and stops at the first that
    // acknowledges it, so the patterns go ahead of any @Event(MessageEvent.class) handler.
    registrar.registerMessages(app);
    registrar.registerEvents(app);
    registrar.requireNoEventHandlerBesideFunctions();
    registrar.register(
        Function.class,
        annotation -> new Id(annotation.value(), annotation.pattern()),
        (bean, method) ->
            methodBindingFactory.createForFunction(
                bean, method, completesLater(method), functionExecutor),
        request -> request.getEvent().getFunction().getCallbackId(),
        (pattern, binding) -> app.function(pattern, binding::invoke));
    registrar.register(
        SlashCommand.class,
        annotation -> new Id(annotation.value(), annotation.pattern()),
        handler(SlashCommandRequest.class, SlashCommandContext.class),
        request -> request.getPayload().getCommand(),
        (pattern, binding) -> app.command(pattern, binding::invoke));
    registrar.register(
        BlockAction.class,
        annotation -> new Id(annotation.value(), annotation.pattern()),
        handler(BlockActionRequest.class, ActionContext.class),
        request -> request.getPayload().getActions().getFirst().getActionId(),
        (pattern, binding) -> app.blockAction(pattern, binding::invoke));
    registrar.register(
        BlockSuggestion.class,
        annotation -> new Id(annotation.value(), annotation.pattern()),
        handler(BlockSuggestionRequest.class, BlockSuggestionContext.class),
        request -> request.getPayload().getActionId(),
        (pattern, binding) -> app.blockSuggestion(pattern, binding::invoke));
    registrar.register(
        GlobalShortcut.class,
        annotation -> new Id(annotation.value(), annotation.pattern()),
        handler(GlobalShortcutRequest.class, GlobalShortcutContext.class),
        request -> request.getPayload().getCallbackId(),
        (pattern, binding) -> app.globalShortcut(pattern, binding::invoke));
    registrar.register(
        MessageShortcut.class,
        annotation -> new Id(annotation.value(), annotation.pattern()),
        handler(MessageShortcutRequest.class, MessageShortcutContext.class),
        request -> request.getPayload().getCallbackId(),
        (pattern, binding) -> app.messageShortcut(pattern, binding::invoke));
    registrar.register(
        ViewSubmission.class,
        annotation -> new Id(annotation.value(), annotation.pattern()),
        handler(ViewSubmissionRequest.class, ViewSubmissionContext.class),
        request -> request.getPayload().getView().getCallbackId(),
        (pattern, binding) -> app.viewSubmission(pattern, binding::invoke));
    registrar.register(
        ViewClosed.class,
        annotation -> new Id(annotation.value(), annotation.pattern()),
        handler(ViewClosedRequest.class, DefaultContext.class),
        request -> request.getPayload().getView().getCallbackId(),
        (pattern, binding) -> app.viewClosed(pattern, binding::invoke));
    registrar.register(
        DialogSubmission.class,
        annotation -> new Id(annotation.value(), annotation.pattern()),
        handler(DialogSubmissionRequest.class, DialogSubmissionContext.class),
        request -> request.getPayload().getCallbackId(),
        (pattern, binding) -> app.dialogSubmission(pattern, binding::invoke));
    registrar.register(
        DialogSuggestion.class,
        annotation -> new Id(annotation.value(), annotation.pattern()),
        handler(DialogSuggestionRequest.class, DialogSuggestionContext.class),
        request -> request.getPayload().getCallbackId(),
        (pattern, binding) -> app.dialogSuggestion(pattern, binding::invoke));
    registrar.register(
        DialogCancellation.class,
        annotation -> new Id(annotation.value(), annotation.pattern()),
        handler(DialogCancellationRequest.class, DialogCancellationContext.class),
        request -> request.getPayload().getCallbackId(),
        (pattern, binding) -> app.dialogCancellation(pattern, binding::invoke));
    registrar.register(
        AttachmentAction.class,
        annotation -> new Id(annotation.value(), annotation.pattern()),
        handler(AttachmentActionRequest.class, AttachmentActionContext.class),
        request -> request.getPayload().getCallbackId(),
        (pattern, binding) -> app.attachmentAction(pattern, binding::invoke));
  }

  private static boolean completesLater(Method method) {
    return AnnotatedElementUtils.findMergedAnnotation(method, Function.class).completesLater();
  }

  /** Replaces the {@code ${...}} placeholders in an annotation's value. */
  private String resolve(String value) {
    return applicationContext.getEnvironment().resolveRequiredPlaceholders(value);
  }

  /** A controller bean and the class that declares its handlers, which a proxy may hide. */
  private record Controller(Object bean, Class<?> type) {
    private static Controller of(Object bean) {
      return new Controller(bean, AopProxyUtils.ultimateTargetClass(bean));
    }

    private <A extends Annotation> Map<Method, A> handlers(Class<A> annotationType) {
      return MethodIntrospector.selectMethods(
          type,
          (MethodIntrospector.MetadataLookup<A>)
              method -> AnnotatedElementUtils.findMergedAnnotation(method, annotationType));
    }
  }

  private <R, C extends Context> BiFunction<Object, Method, MethodBinding<R, C>> handler(
      Class<R> requestType, Class<C> contextType) {
    return (bean, method) -> methodBindingFactory.create(bean, method, requestType, contextType);
  }

  /** Reads what an annotation says to handle. */
  @FunctionalInterface
  private interface IdReader<A> {
    Id read(A annotation);
  }

  /** What an annotation says to handle: one ID, or the IDs that match a pattern. */
  private record Id(String value, String pattern) {

    private String describe(String annotation) {
      return pattern.isEmpty()
          ? annotation + "(\"" + value + "\")"
          : annotation + "(pattern = \"" + pattern + "\")";
    }
  }

  /** Registers the handlers of one {@link App} and rejects two for the same thing. */
  private final class Registrar {

    private final List<Controller> controllers;
    private final Map<String, Method> registered = new HashMap<>();

    private Registrar(List<Controller> controllers) {
      this.controllers = controllers;
    }

    private void registerMessages(App app) {
      for (var controller : controllers) {
        controller
            .handlers(Message.class)
            .forEach(
                (method, annotation) -> {
                  var pattern = resolve(annotation.value());
                  claim("@Message(\"" + pattern + "\")", method);
                  var binding =
                      methodBindingFactory.createForEvent(
                          controller.bean(), method, MessageEvent.class);
                  app.message(Pattern.compile(pattern), binding::invoke);
                });
      }
    }

    private void registerEvents(App app) {
      for (var controller : controllers) {
        controller
            .handlers(Event.class)
            .forEach(
                (method, annotation) -> {
                  claim("@Event(" + annotation.value().getSimpleName() + ".class)", method);

                  registerEvent(app, controller, method, annotation.value());
                });
      }
    }

    private <E extends com.slack.api.model.event.Event> void registerEvent(
        App app, Controller controller, Method method, Class<E> eventType) {
      var binding = methodBindingFactory.createForEvent(controller.bean(), method, eventType);
      app.event(eventType, binding::invoke);
    }

    private <A extends Annotation, R, C extends Context> void register(
        Class<A> annotationType,
        IdReader<A> id,
        BiFunction<Object, Method, MethodBinding<R, C>> bindingFactory,
        IdHandlers.RequestId<R> requestId,
        BiConsumer<Pattern, MethodBinding<R, C>> registration) {
      var handlers = new IdHandlers<R, C>("@" + annotationType.getSimpleName(), requestId);
      for (var controller : controllers) {
        controller
            .handlers(annotationType)
            .forEach(
                (method, annotation) -> {
                  var resolved = resolveId(id.read(annotation), handlers.annotation(), method);
                  claim(resolved.describe(handlers.annotation()), method);
                  var binding = bindingFactory.apply(controller.bean(), method);
                  if (resolved.pattern().isEmpty()) {
                    handlers.add(resolved.value(), binding);
                  } else {
                    handlers.add(Pattern.compile(resolved.pattern()), method, binding);
                  }
                });
      }
      handlers.register(registration);
    }

    private Id resolveId(Id id, String annotation, Method method) {
      if (id.value().isEmpty() == id.pattern().isEmpty()) {
        throw new IllegalArgumentException(
            String.format("%s of %s needs either a value or a pattern.", annotation, method));
      }
      return new Id(resolve(id.value()), resolve(id.pattern()));
    }

    /** That handler would acknowledge every function's event, so no function would ever run. */
    private void requireNoEventHandlerBesideFunctions() {
      var event = registered.get("@Event(FunctionExecutedEvent.class)");
      if (event != null
          && controllers.stream()
              .anyMatch(controller -> !controller.handlers(Function.class).isEmpty())) {
        throw new IllegalStateException(
            "@Event(FunctionExecutedEvent.class) on "
                + event
                + " keeps every @Function from running.");
      }
    }

    private void claim(String handled, Method method) {
      var earlier = registered.putIfAbsent(handled, method);
      if (earlier != null) {
        throw new IllegalStateException(
            String.format("%s has two handlers: %s and %s", handled, earlier, method));
      }
      log.debug("Registering {} handler: {}", handled, method);
    }
  }
}
