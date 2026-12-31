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
package org.jwcarman.slack.bolt.core.aot;

import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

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
import org.jwcarman.slack.bolt.annotation.bind.Block;
import org.jwcarman.slack.bolt.annotation.bind.Form;
import org.springframework.aot.hint.BindingReflectionHintsRegistrar;
import org.springframework.aot.hint.ExecutableMode;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.TypeReference;
import org.springframework.beans.factory.aot.BeanRegistrationAotContribution;
import org.springframework.beans.factory.aot.BeanRegistrationAotProcessor;
import org.springframework.beans.factory.support.RegisteredBean;
import org.springframework.core.MethodIntrospector;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.util.ClassUtils;

import com.slack.api.bolt.context.builtin.ViewSubmissionContext;
import com.slack.api.bolt.request.builtin.ViewSubmissionRequest;
import com.slack.api.bolt.response.Response;

/**
 * Lets a native image find and call the handler methods of the application's {@link
 * SlackController} beans, fill in their {@link Form} and {@link Block} records, and send the
 * objects they return as JSON.
 */
final class SlackControllerAotProcessor implements BeanRegistrationAotProcessor {

  /** The annotations that make a method a handler. */
  static final List<Class<? extends Annotation>> HANDLER_ANNOTATIONS =
      List.of(
          AttachmentAction.class,
          BlockAction.class,
          BlockSuggestion.class,
          DialogCancellation.class,
          DialogSubmission.class,
          DialogSuggestion.class,
          Event.class,
          GlobalShortcut.class,
          Message.class,
          MessageShortcut.class,
          SlashCommand.class,
          ViewClosed.class,
          ViewSubmission.class);

  private final BindingReflectionHintsRegistrar bindings = new BindingReflectionHintsRegistrar();

  @Override
  public BeanRegistrationAotContribution processAheadOfTime(RegisteredBean registeredBean) {
    var type = ClassUtils.getUserClass(registeredBean.getBeanClass());
    if (!AnnotatedElementUtils.hasAnnotation(type, SlackController.class)) {
      return null;
    }
    var handlers = handlerMethods(type);
    return (generationContext, code) ->
        handlers.forEach(handler -> register(generationContext.getRuntimeHints(), handler));
  }

  private static Set<Method> handlerMethods(Class<?> type) {
    return MethodIntrospector.selectMethods(
        type,
        (Method method) ->
            HANDLER_ANNOTATIONS.stream()
                .anyMatch(annotation -> AnnotatedElementUtils.hasAnnotation(method, annotation)));
  }

  private void register(RuntimeHints hints, Method handler) {
    var reflection = hints.reflection();
    reflection.registerMethod(handler, ExecutableMode.INVOKE);
    Stream.of(handler.getParameters())
        .filter(parameter -> isInput(handler, parameter))
        .forEach(
            input -> bindings.registerReflectionHints(reflection, input.getParameterizedType()));
    if (handler.getReturnType() != Response.class) {
      bindings.registerReflectionHints(reflection, handler.getGenericReturnType());
    }
    var event = AnnotatedElementUtils.findMergedAnnotation(handler, Event.class);
    if (event != null) {
      // an event that Bolt does not know, but the application does
      BoltRuntimeHints.registerJsonType(hints, TypeReference.of(event.value()));
    }
  }

  /**
   * Whether a modal's inputs fill the parameter: its request and context are not annotated either.
   */
  private static boolean isInput(Method handler, Parameter parameter) {
    return parameter.isAnnotationPresent(Form.class)
        || parameter.isAnnotationPresent(Block.class)
        || AnnotatedElementUtils.hasAnnotation(handler, ViewSubmission.class)
            && !parameter.getType().isAssignableFrom(ViewSubmissionRequest.class)
            && !parameter.getType().isAssignableFrom(ViewSubmissionContext.class);
  }
}
