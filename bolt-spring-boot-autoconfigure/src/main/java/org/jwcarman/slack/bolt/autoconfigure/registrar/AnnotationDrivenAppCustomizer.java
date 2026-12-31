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
package org.jwcarman.slack.bolt.autoconfigure.registrar;

import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Function;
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
import org.jwcarman.slack.bolt.annotation.SlashCommand;
import org.jwcarman.slack.bolt.annotation.ViewClosed;
import org.jwcarman.slack.bolt.annotation.ViewSubmission;
import org.jwcarman.slack.bolt.annotation.bind.MessageText;
import org.jwcarman.slack.bolt.autoconfigure.SlackAppCustomizer;
import org.jwcarman.slack.bolt.autoconfigure.method.MethodBinding;
import org.jwcarman.slack.bolt.autoconfigure.method.MethodBindingFactory;
import org.jwcarman.slack.bolt.autoconfigure.parameter.MessageTextParameterBinding;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.aop.framework.AopProxyUtils;
import org.springframework.context.ApplicationContext;
import org.springframework.core.MethodIntrospector;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.annotation.AnnotatedMethod;

import com.slack.api.app_backend.events.payload.EventsApiPayload;
import com.slack.api.bolt.App;
import com.slack.api.bolt.context.Context;
import com.slack.api.bolt.context.builtin.ActionContext;
import com.slack.api.bolt.context.builtin.AttachmentActionContext;
import com.slack.api.bolt.context.builtin.BlockSuggestionContext;
import com.slack.api.bolt.context.builtin.DefaultContext;
import com.slack.api.bolt.context.builtin.DialogCancellationContext;
import com.slack.api.bolt.context.builtin.DialogSubmissionContext;
import com.slack.api.bolt.context.builtin.DialogSuggestionContext;
import com.slack.api.bolt.context.builtin.EventContext;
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

/**
 * Scans for {@link SlackController}-annotated beans and registers their handler methods with the
 * Bolt {@link App}. {@code ${...}} placeholders in the annotations' values are resolved against the
 * application's properties.
 */
public class AnnotationDrivenAppCustomizer implements SlackAppCustomizer {

  private static final Logger log = LoggerFactory.getLogger(AnnotationDrivenAppCustomizer.class);

  private final ApplicationContext applicationContext;
  private final MethodBindingFactory methodBindingFactory;

  /**
   * Creates a new customizer that scans for annotated handler methods.
   *
   * @param applicationContext the Spring application context to scan for beans
   * @param methodBindingFactory the factory used to create method bindings
   */
  public AnnotationDrivenAppCustomizer(
      ApplicationContext applicationContext, MethodBindingFactory methodBindingFactory) {
    this.applicationContext = applicationContext;
    this.methodBindingFactory = methodBindingFactory;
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
    registrar.register(
        SlashCommand.class,
        SlashCommand::value,
        SlashCommandRequest.class,
        SlashCommandContext.class,
        (command, binding) -> app.command(command, binding::invoke));
    registrar.register(
        BlockAction.class,
        BlockAction::value,
        BlockActionRequest.class,
        ActionContext.class,
        (actionId, binding) -> app.blockAction(actionId, binding::invoke));
    registrar.register(
        BlockSuggestion.class,
        BlockSuggestion::value,
        BlockSuggestionRequest.class,
        BlockSuggestionContext.class,
        (actionId, binding) -> app.blockSuggestion(actionId, binding::invoke));
    registrar.register(
        GlobalShortcut.class,
        GlobalShortcut::value,
        GlobalShortcutRequest.class,
        GlobalShortcutContext.class,
        (callbackId, binding) -> app.globalShortcut(callbackId, binding::invoke));
    registrar.register(
        MessageShortcut.class,
        MessageShortcut::value,
        MessageShortcutRequest.class,
        MessageShortcutContext.class,
        (callbackId, binding) -> app.messageShortcut(callbackId, binding::invoke));
    registrar.register(
        ViewSubmission.class,
        ViewSubmission::value,
        ViewSubmissionRequest.class,
        ViewSubmissionContext.class,
        (callbackId, binding) -> app.viewSubmission(callbackId, binding::invoke));
    registrar.register(
        ViewClosed.class,
        ViewClosed::value,
        ViewClosedRequest.class,
        DefaultContext.class,
        (callbackId, binding) -> app.viewClosed(callbackId, binding::invoke));
    registrar.register(
        DialogSubmission.class,
        DialogSubmission::value,
        DialogSubmissionRequest.class,
        DialogSubmissionContext.class,
        (callbackId, binding) -> app.dialogSubmission(callbackId, binding::invoke));
    registrar.register(
        DialogSuggestion.class,
        DialogSuggestion::value,
        DialogSuggestionRequest.class,
        DialogSuggestionContext.class,
        (callbackId, binding) -> app.dialogSuggestion(callbackId, binding::invoke));
    registrar.register(
        DialogCancellation.class,
        DialogCancellation::value,
        DialogCancellationRequest.class,
        DialogCancellationContext.class,
        (callbackId, binding) -> app.dialogCancellation(callbackId, binding::invoke));
    registrar.register(
        AttachmentAction.class,
        AttachmentAction::value,
        AttachmentActionRequest.class,
        AttachmentActionContext.class,
        (callbackId, binding) -> app.attachmentAction(callbackId, binding::invoke));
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
                      methodBindingFactory.create(
                          controller.bean(), method, EventsApiPayload.class, EventContext.class);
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
                  requireText(annotation.value(), method);
                  var binding =
                      methodBindingFactory.create(
                          controller.bean(), method, EventsApiPayload.class, EventContext.class);
                  app.event(annotation.value(), binding::invoke);
                });
      }
    }

    private void requireText(Class<?> type, Method method) {
      var wantsText =
          Arrays.stream(new AnnotatedMethod(method).getMethodParameters())
              .anyMatch(parameter -> parameter.hasParameterAnnotation(MessageText.class));
      if (wantsText && !MessageTextParameterBinding.supportsEvent(type)) {
        throw new IllegalArgumentException(
            String.format(
                "The @MessageText parameter of %s has no value: a %s does not have one.",
                method, type.getSimpleName()));
      }
    }

    private <A extends Annotation, R, C extends Context> void register(
        Class<A> annotationType,
        Function<A, String> value,
        Class<R> requestType,
        Class<C> contextType,
        BiConsumer<String, MethodBinding<R, C>> registration) {
      for (var controller : controllers) {
        controller
            .handlers(annotationType)
            .forEach(
                (method, annotation) -> {
                  var resolved = resolve(value.apply(annotation));
                  claim("@" + annotationType.getSimpleName() + "(\"" + resolved + "\")", method);
                  registration.accept(
                      resolved,
                      methodBindingFactory.create(
                          controller.bean(), method, requestType, contextType));
                });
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
