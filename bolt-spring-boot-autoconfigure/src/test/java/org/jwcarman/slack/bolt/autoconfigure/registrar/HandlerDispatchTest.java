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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

import org.aopalliance.intercept.MethodInterceptor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.jwcarman.slack.bolt.annotation.Event;
import org.jwcarman.slack.bolt.annotation.Message;
import org.jwcarman.slack.bolt.annotation.SlackController;
import org.jwcarman.slack.bolt.annotation.SlashCommand;
import org.jwcarman.slack.bolt.annotation.ViewSubmission;
import org.jwcarman.slack.bolt.annotation.bind.UserId;
import org.jwcarman.slack.bolt.autoconfigure.SlackHandlerInvocationException;
import org.jwcarman.slack.bolt.autoconfigure.TestRequests;
import org.jwcarman.slack.bolt.autoconfigure.method.MethodBindingFactory;
import org.jwcarman.slack.bolt.autoconfigure.parameter.ParameterBindingFactory;
import org.springframework.aop.framework.AopProxyUtils;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.beans.factory.support.RootBeanDefinition;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.core.convert.support.DefaultConversionService;

import com.slack.api.Slack;
import com.slack.api.SlackConfig;
import com.slack.api.bolt.App;
import com.slack.api.bolt.AppConfig;
import com.slack.api.bolt.request.RequestHeaders;
import com.slack.api.bolt.request.builtin.EventRequest;
import com.slack.api.bolt.request.builtin.SlashCommandRequest;
import com.slack.api.methods.SlackApiException;
import com.slack.api.model.event.AppMentionEvent;
import com.slack.api.model.event.MessageEvent;
import com.sun.net.httpserver.HttpServer;

/** Sends requests through Bolt to annotated handlers. */
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class HandlerDispatchTest {

  private static final List<String> CALLS = new ArrayList<>();

  @BeforeEach
  void forget_earlier_calls() {
    CALLS.clear();
  }

  @SlackController
  static class PackagePrivateHandlers {
    @SlashCommand("/public")
    public String publicMethod() {
      return "public";
    }

    @SlashCommand("/package")
    String packagePrivateMethod() {
      return "package";
    }
  }

  @Nested
  class A_package_private_controller {

    @Test
    void has_its_public_methods_called() throws Exception {
      var app = app(new PackagePrivateHandlers());

      assertThat(app.run(command("/public")).getBody()).isEqualTo("public");
    }

    @Test
    void has_its_package_private_methods_called() throws Exception {
      var app = app(new PackagePrivateHandlers());

      assertThat(app.run(command("/package")).getBody()).isEqualTo("package");
    }
  }

  interface Greeter {
    @SlashCommand("/greet")
    String greet(@UserId String userId);
  }

  @SlackController
  static class InterfaceAnnotatedGreeter implements Greeter {
    @Override
    public String greet(String userId) {
      return "Hello, " + userId;
    }
  }

  interface PlainGreeter {
    String greet(String userId);
  }

  @SlackController
  static class ClassAnnotatedGreeter implements PlainGreeter {
    @Override
    @SlashCommand("/greet")
    public String greet(@UserId String userId) {
      return "Hello, " + userId;
    }

    @SlashCommand("/other")
    public String notOnTheInterface() {
      return "other";
    }
  }

  @SlackController
  static class ProxiableGreeter implements PlainGreeter {
    @Override
    @SlashCommand("/greet")
    public String greet(@UserId String userId) {
      return "Hello, " + userId;
    }
  }

  @Nested
  class A_controller_with_an_interface {

    @Test
    void inherits_the_annotations_of_the_interface() throws Exception {
      var app = app(new InterfaceAnnotatedGreeter());

      assertThat(app.run(command("/greet")).getBody()).isEqualTo("Hello, U1");
    }

    @Test
    void is_called_through_its_JDK_proxy() throws Exception {
      var app = app(proxy(new ProxiableGreeter(), false));

      assertThat(app.run(command("/greet")).getBody()).isEqualTo("Hello, U1");
      assertThat(CALLS).containsExactly("advice");
    }

    @Test
    void is_called_through_its_class_proxy() throws Exception {
      var app = app(proxy(new ProxiableGreeter(), true));

      assertThat(app.run(command("/greet")).getBody()).isEqualTo("Hello, U1");
      assertThat(CALLS).containsExactly("advice");
    }

    @Test
    void fails_at_startup_when_its_JDK_proxy_hides_a_handler() {
      var controller = proxy(new ClassAnnotatedGreeter(), false);

      assertThatThrownBy(() -> app(controller))
          .isInstanceOf(IllegalStateException.class)
          .hasMessageContaining("notOnTheInterface");
    }

    private Object proxy(Object target, boolean targetClass) {
      var factory = new ProxyFactory(target);
      factory.setProxyTargetClass(targetClass);
      factory.addAdvice(
          (MethodInterceptor)
              invocation -> {
                CALLS.add("advice");
                return invocation.proceed();
              });
      return factory.getProxy();
    }
  }

  @SlackController
  static class CatchAllMessages {
    @Event(MessageEvent.class)
    void any() {
      CALLS.add("any");
    }
  }

  @SlackController
  static class HelloMessages {
    @Message("hello")
    void hello() {
      CALLS.add("hello");
    }
  }

  @Nested
  class A_message_pattern {

    @Test
    void comes_before_a_catch_all_event_handler() throws Exception {
      var app = app(new CatchAllMessages(), new HelloMessages());

      app.run(message("hello"));
      app.run(message("goodbye"));

      assertThat(CALLS).containsExactly("hello", "any");
    }
  }

  @SlackController
  static class DuplicateCommands {
    @SlashCommand("/dup")
    void first() {
      CALLS.add("first");
    }

    @SlashCommand("/dup")
    void second() {
      CALLS.add("second");
    }
  }

  @SlackController
  static class FirstMention {
    @Event(AppMentionEvent.class)
    void first() {
      CALLS.add("first");
    }
  }

  @SlackController
  static class SecondMention {
    @Event(AppMentionEvent.class)
    void second() {
      CALLS.add("second");
    }
  }

  @Nested
  class Two_handlers_for_the_same_thing {

    @Test
    void fail_at_startup() {
      var controller = new DuplicateCommands();

      assertThatThrownBy(() -> app(controller))
          .isInstanceOf(IllegalStateException.class)
          .hasMessageContaining("@SlashCommand(\"/dup\")")
          .hasMessageContaining("first")
          .hasMessageContaining("second");
    }

    @Test
    void fail_at_startup_across_controllers() {
      var first = new FirstMention();
      var second = new SecondMention();

      assertThatThrownBy(() -> app(first, second))
          .isInstanceOf(IllegalStateException.class)
          .hasMessageContaining("AppMentionEvent")
          .hasMessageContaining("FirstMention")
          .hasMessageContaining("SecondMention");
    }
  }

  @SlackController
  static class ThrowingHandlers {
    @SlashCommand("/runtime")
    void runtime() {
      throw new IllegalStateException("runtime");
    }

    @SlashCommand("/io")
    void io() throws IOException {
      throw new IOException("io");
    }

    @SlashCommand("/error")
    void error() {
      throw new AssertionError("error");
    }

    @Event(MessageEvent.class)
    void event() throws Exception {
      throw new InterruptedException("event");
    }

    @SlashCommand("/checked")
    void checked() throws Exception {
      throw new InterruptedException("checked");
    }
  }

  @SlackController
  static class CallsSlack {
    private final SlackConfig config = new SlackConfig();

    CallsSlack(String url) {
      config.setMethodsEndpointUrlPrefix(url);
    }

    @SlashCommand("/call")
    void call() throws IOException, SlackApiException {
      Slack.getInstance(config).methods("xoxb-test").authTest(request -> request);
    }
  }

  @Nested
  class An_exception_from_a_handler {

    @Test
    void passes_through_when_unchecked() {
      var app = app(new ThrowingHandlers());
      var request = command("/runtime");

      assertThatThrownBy(() -> app.run(request))
          .isExactlyInstanceOf(IllegalStateException.class)
          .hasMessage("runtime");
    }

    @Test
    void passes_through_when_Bolt_declares_it() {
      var app = app(new ThrowingHandlers());
      var request = command("/io");

      assertThatThrownBy(() -> app.run(request))
          .isExactlyInstanceOf(IOException.class)
          .hasMessage("io");
    }

    @Test
    void passes_through_when_Slack_rejects_a_call() throws Exception {
      var slack = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
      slack.createContext(
          "/",
          exchange -> {
            exchange.sendResponseHeaders(500, -1);
            exchange.close();
          });
      slack.start();
      try {
        var app = app(new CallsSlack("http:/" + slack.getAddress() + "/"));
        var request = command("/call");

        assertThatThrownBy(() -> app.run(request)).isExactlyInstanceOf(SlackApiException.class);
      } finally {
        slack.stop(0);
      }
    }

    @Test
    void passes_through_when_it_is_an_error() {
      var app = app(new ThrowingHandlers());
      var request = command("/error");

      assertThatThrownBy(() -> app.run(request))
          .isExactlyInstanceOf(AssertionError.class)
          .hasMessage("error");
    }

    @Test
    void reaches_Bolt_from_an_event_handler_too() {
      var app = app(new ThrowingHandlers());
      var request = message("hello");

      assertThatThrownBy(() -> app.run(request))
          .isInstanceOf(SlackHandlerInvocationException.class)
          .hasRootCauseMessage("event");
    }

    @Test
    void is_wrapped_once_when_it_is_any_other_checked_exception() {
      var app = app(new ThrowingHandlers());
      var request = command("/checked");

      assertThatThrownBy(() -> app.run(request))
          .isInstanceOf(SlackHandlerInvocationException.class)
          .hasMessageContaining("checked")
          .cause()
          .isExactlyInstanceOf(InterruptedException.class);
    }
  }

  @SlackController
  static class TextFromAModal {
    @ViewSubmission("form")
    String submitted() {
      return "Thanks!";
    }
  }

  @SlackController
  static class PrimitiveReturn {
    @SlashCommand("/count")
    int count() {
      return 1;
    }
  }

  @SlackController
  static class AsyncReturn {
    @SlashCommand("/later")
    CompletableFuture<String> later() {
      return CompletableFuture.completedFuture("done");
    }
  }

  @SlackController
  static class StageReturn {
    @SlashCommand("/stage")
    CompletionStage<String> stage() {
      return CompletableFuture.completedStage("done");
    }
  }

  @Nested
  class A_return_type_Slack_cannot_use {

    @Test
    void fails_at_startup_when_it_is_text_from_a_modal() {
      var controller = new TextFromAModal();

      assertThatThrownBy(() -> app(controller))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("submitted")
          .hasMessageContaining("@ViewSubmission");
    }

    @Test
    void fails_at_startup_when_it_is_primitive() {
      var controller = new PrimitiveReturn();

      assertThatThrownBy(() -> app(controller))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("count")
          .hasMessageContaining("int");
    }

    @Test
    void fails_at_startup_when_it_is_asynchronous() {
      var controller = new AsyncReturn();

      assertThatThrownBy(() -> app(controller))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("later")
          .hasMessageContaining("CompletableFuture");
    }

    @Test
    void fails_at_startup_when_it_is_a_completion_stage() {
      var controller = new StageReturn();

      assertThatThrownBy(() -> app(controller))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("stage")
          .hasMessageContaining("CompletionStage");
    }
  }

  /** An app without Bolt's middleware, which would check signatures and call Slack. */
  private static App app(Object... controllers) {
    var app =
        new App(
            AppConfig.builder().singleTeamBotToken("xoxb-test").signingSecret("test").build(),
            new ArrayList<>());
    try (var context = new GenericApplicationContext()) {
      for (var controller : controllers) {
        // As component scanning does: the definition names the class, even of a proxied bean.
        var definition = new RootBeanDefinition(AopProxyUtils.ultimateTargetClass(controller));
        definition.setInstanceSupplier(() -> controller);
        context.registerBeanDefinition("controller" + context.getBeanDefinitionCount(), definition);
      }
      context.refresh();
      new AnnotationDrivenAppCustomizer(
              context,
              new MethodBindingFactory(
                  new ParameterBindingFactory(DefaultConversionService.getSharedInstance())))
          .customize(app);
    }
    return app;
  }

  private static SlashCommandRequest command(String command) {
    return TestRequests.slashCommand("command=" + command + "&user_id=U1");
  }

  private static EventRequest message(String text) {
    return new EventRequest(
        """
        {"type":"event_callback","team_id":"T1",\
        "event":{"type":"message","text":"%s","channel":"C1","user":"U1","ts":"1.1"}}"""
            .formatted(text),
        new RequestHeaders(Map.of()));
  }
}
