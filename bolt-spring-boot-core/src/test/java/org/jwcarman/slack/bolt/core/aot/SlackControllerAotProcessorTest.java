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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.aot.hint.predicate.RuntimeHintsPredicates.reflection;

import java.lang.annotation.Annotation;
import java.lang.annotation.ElementType;
import java.lang.annotation.Target;
import java.util.List;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.jwcarman.slack.bolt.annotation.BlockAction;
import org.jwcarman.slack.bolt.annotation.Event;
import org.jwcarman.slack.bolt.annotation.Function;
import org.jwcarman.slack.bolt.annotation.SlackController;
import org.jwcarman.slack.bolt.annotation.SlashCommand;
import org.jwcarman.slack.bolt.annotation.ViewSubmission;
import org.jwcarman.slack.bolt.annotation.bind.Block;
import org.jwcarman.slack.bolt.annotation.bind.Form;
import org.springframework.aot.hint.MemberCategory;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.test.generate.TestGenerationContext;
import org.springframework.beans.factory.annotation.AnnotatedBeanDefinition;
import org.springframework.beans.factory.aot.AotServices;
import org.springframework.beans.factory.aot.BeanRegistrationAotContribution;
import org.springframework.beans.factory.aot.BeanRegistrationAotProcessor;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.beans.factory.support.RegisteredBean;
import org.springframework.beans.factory.support.RootBeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.classreading.MetadataReader;
import org.springframework.util.ClassUtils;

import com.slack.api.bolt.context.builtin.ViewSubmissionContext;
import com.slack.api.bolt.request.builtin.ViewSubmissionRequest;
import com.slack.api.bolt.response.Response;
import com.slack.api.model.event.AppMentionEvent;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class SlackControllerAotProcessorTest {

  private final SlackControllerAotProcessor processor = new SlackControllerAotProcessor();

  enum Priority {
    HIGH
  }

  record Ticket(String title, Priority priority) {}

  record Survey(String answer) {}

  record Order(String item) {}

  record Parcel(String address) {}

  record Delivery(String place) {}

  enum Size {
    SMALL
  }

  record Detail(int count) {}

  record Status(List<Detail> details) {}

  static class CustomEvent extends AppMentionEvent {
    private static final long serialVersionUID = 1L;
  }

  static class Inherited {
    @SlashCommand("/inherited")
    void inherited() {
      // only its signature matters
    }
  }

  @SlackController
  static class Controller extends Inherited {
    @ViewSubmission("ticket")
    void ticket(ViewSubmissionContext context, @Block("ticket") Ticket ticket) {
      // only its signature matters
    }

    @ViewSubmission("survey")
    void survey(@Form Survey survey) {
      // only its signature matters
    }

    @ViewSubmission("order")
    void order(Order order, List<Size> sizes, ViewSubmissionRequest request) {
      // only its signature matters
    }

    @Function("deliver")
    Delivery deliver(Parcel parcel) {
      return new Delivery(parcel.address());
    }

    @BlockAction("status")
    Status status() {
      return new Status(List.of());
    }

    @BlockAction("response")
    Response response() {
      return Response.ok();
    }

    @Event(CustomEvent.class)
    void custom(CustomEvent event) {
      // only its signature matters
    }

    void helper() {
      // only its signature matters
    }
  }

  static class NoController {
    @SlashCommand("/ignored")
    void ignored() {
      // only its signature matters
    }
  }

  @Test
  void a_handler_method_can_be_called() {
    var hints = hints(Controller.class);

    assertThat(reflection().onMethodInvocation(Controller.class, "ticket")).accepts(hints);
    assertThat(reflection().onMethodInvocation(Inherited.class, "inherited")).accepts(hints);
    assertThat(reflection().onMethodInvocation(Controller.class, "helper").negate()).accepts(hints);
  }

  @Test
  void a_block_record_can_be_created() throws NoSuchMethodException {
    var hints = hints(Controller.class);

    assertThat(
            reflection()
                .onConstructorInvocation(
                    Ticket.class.getDeclaredConstructor(String.class, Priority.class)))
        .accepts(hints);
    assertThat(reflection().onType(Priority.class)).accepts(hints);
    assertThat(reflection().onType(ViewSubmissionContext.class).negate()).accepts(hints);
  }

  @Test
  void a_form_record_can_be_created() throws NoSuchMethodException {
    assertThat(
            reflection().onConstructorInvocation(Survey.class.getDeclaredConstructor(String.class)))
        .accepts(hints(Controller.class));
  }

  @Test
  void inputs_without_an_annotation_can_be_created() throws NoSuchMethodException {
    var hints = hints(Controller.class);

    assertThat(
            reflection().onConstructorInvocation(Order.class.getDeclaredConstructor(String.class)))
        .accepts(hints);
    assertThat(reflection().onType(Size.class)).accepts(hints);
    assertThat(reflection().onType(ViewSubmissionRequest.class).negate()).accepts(hints);
  }

  @Test
  void the_inputs_and_outputs_of_a_function_can_be_used() throws NoSuchMethodException {
    var hints = hints(Controller.class);

    assertThat(
            reflection().onConstructorInvocation(Parcel.class.getDeclaredConstructor(String.class)))
        .accepts(hints);
    assertThat(reflection().onMethodInvocation(Delivery.class, "place")).accepts(hints);
  }

  @Test
  void a_returned_object_can_be_sent_as_json() {
    var hints = hints(Controller.class);

    assertThat(reflection().onFieldAccess(Status.class, "details")).accepts(hints);
    assertThat(reflection().onFieldAccess(Detail.class, "count")).accepts(hints);
    assertThat(reflection().onType(Response.class).negate()).accepts(hints);
  }

  @Test
  void an_event_of_the_application_can_be_read() {
    assertThat(
            reflection()
                .onType(CustomEvent.class)
                .withMemberCategories(
                    MemberCategory.ACCESS_DECLARED_FIELDS,
                    MemberCategory.INVOKE_DECLARED_CONSTRUCTORS))
        .accepts(hints(Controller.class));
  }

  @Test
  void a_bean_that_is_no_controller_needs_nothing() {
    assertThat(contribution(NoController.class)).isNull();
  }

  @Test
  void every_handler_annotation_is_known() {
    assertThat(methodAnnotations())
        .containsExactlyInAnyOrderElementsOf(SlackControllerAotProcessor.HANDLER_ANNOTATIONS);
  }

  @Test
  void spring_finds_the_processor() {
    assertThat(AotServices.factories().load(BeanRegistrationAotProcessor.class))
        .hasAtLeastOneElementOfType(SlackControllerAotProcessor.class);
  }

  private RuntimeHints hints(Class<?> type) {
    var context = new TestGenerationContext();
    contribution(type).applyTo(context, null);
    return context.getRuntimeHints();
  }

  private BeanRegistrationAotContribution contribution(Class<?> type) {
    var beans = new DefaultListableBeanFactory();
    beans.registerBeanDefinition("bean", new RootBeanDefinition(type));
    return processor.processAheadOfTime(RegisteredBean.of(beans, "bean"));
  }

  /** The annotations of the library that go on a method. */
  private static List<Class<? extends Annotation>> methodAnnotations() {
    var scanner =
        new ClassPathScanningCandidateComponentProvider(false) {
          @Override
          protected boolean isCandidateComponent(MetadataReader reader) {
            return reader.getClassMetadata().isAnnotation();
          }

          @Override
          protected boolean isCandidateComponent(AnnotatedBeanDefinition definition) {
            return true;
          }
        };
    return scanner.findCandidateComponents(SlackController.class.getPackageName()).stream()
        .<Class<? extends Annotation>>map(
            bean ->
                ClassUtils.resolveClassName(bean.getBeanClassName(), null)
                    .asSubclass(Annotation.class))
        .filter(
            type -> List.of(type.getAnnotation(Target.class).value()).contains(ElementType.METHOD))
        .toList();
  }
}
