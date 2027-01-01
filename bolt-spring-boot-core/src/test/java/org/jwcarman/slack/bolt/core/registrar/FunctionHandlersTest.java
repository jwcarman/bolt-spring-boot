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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.jwcarman.slack.bolt.annotation.Event;
import org.jwcarman.slack.bolt.annotation.Function;
import org.jwcarman.slack.bolt.annotation.SlackController;
import org.jwcarman.slack.bolt.annotation.SlashCommand;
import org.jwcarman.slack.bolt.annotation.bind.ChannelId;
import org.jwcarman.slack.bolt.annotation.bind.FunctionInput;
import org.jwcarman.slack.bolt.annotation.bind.TeamId;
import org.jwcarman.slack.bolt.annotation.bind.UserId;
import org.jwcarman.slack.bolt.core.FunctionFailedException;
import org.jwcarman.slack.bolt.core.method.MethodBindingFactory;
import org.jwcarman.slack.bolt.core.parameter.ParameterBindingFactory;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.convert.support.DefaultConversionService;

import com.slack.api.Slack;
import com.slack.api.SlackConfig;
import com.slack.api.app_backend.events.payload.EventsApiPayload;
import com.slack.api.bolt.App;
import com.slack.api.bolt.AppConfig;
import com.slack.api.bolt.context.builtin.EventContext;
import com.slack.api.bolt.request.RequestHeaders;
import com.slack.api.bolt.request.builtin.EventRequest;
import com.slack.api.model.event.FunctionExecutedEvent;
import com.sun.net.httpserver.HttpServer;

/** Workflow functions: their inputs, their outputs and how they end. */
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class FunctionHandlersTest {

  private static final List<Object> RECEIVED = new ArrayList<>();

  private final List<Map<String, String>> calls = new ArrayList<>();
  private final Map<String, String> answers = new LinkedHashMap<>();
  private HttpServer slack;

  @BeforeEach
  void start_slack() throws IOException {
    RECEIVED.clear();
    slack = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    slack.createContext(
        "/",
        exchange -> {
          try (exchange) {
            var method = exchange.getRequestURI().getPath().substring(1);
            var form = new LinkedHashMap<String, String>();
            form.put("method", method);
            var body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            for (var field : body.split("&")) {
              var parts = field.split("=", 2);
              form.put(parts[0], URLDecoder.decode(parts[1], StandardCharsets.UTF_8));
            }
            calls.add(form);
            var answer = answers.getOrDefault(method, "{\"ok\": true}").getBytes();
            exchange.sendResponseHeaders(answer.length == 0 ? 500 : 200, answer.length);
            exchange.getResponseBody().write(answer);
          }
        });
    slack.start();
  }

  @AfterEach
  void stop_slack() {
    slack.stop(0);
  }

  enum Priority {
    LOW,
    HIGH
  }

  record Order(
      String title,
      Priority priority,
      @FunctionInput("e-mail address") String email,
      LocalDate dueDate) {}

  @SlackController
  static class Inputs {
    @Function("record")
    void all(Order order, @TeamId String team, EventContext context) {
      RECEIVED.addAll(List.of(order, team, context.getFunctionExecutionId()));
    }

    @Function("values")
    void values(
        String title,
        Priority priority,
        @FunctionInput("e-mail address") String email,
        LocalDate dueDate,
        LocalTime startTime,
        Instant sentAt,
        Set<Priority> several,
        int count) {
      RECEIVED.addAll(List.of(title, priority, email, dueDate, startTime, sentAt, several, count));
    }

    @Function("lists")
    void lists(
        List<LocalDate> days,
        Set<LocalTime> times,
        List<Instant> instants,
        @FunctionInput("several") List<String> texts,
        @FunctionInput("several") String joined) {
      RECEIVED.addAll(List.of(days, times, instants, texts, joined));
    }

    public record Email(String value) {}

    @Function("converted")
    void converted(@FunctionInput("e-mail address") Email email) {
      RECEIVED.add(email);
    }

    @Function("nothing")
    void nothing(String optional, LocalDate dueOptional, Instant later, int number) {
      RECEIVED.addAll(Arrays.asList(optional, dueOptional, later, number));
    }

    @Function("event")
    void event(EventsApiPayload<FunctionExecutedEvent> payload, FunctionExecutedEvent event) {
      RECEIVED.add(payload.getEvent() == event);
    }

    @Function("misspelled")
    void misspelled(String titel) {
      RECEIVED.add(titel);
    }

    @Function("misnamed")
    void misnamed(@FunctionInput("Title") String title) {
      RECEIVED.add(title);
    }

    @Function("unreadable")
    void unreadable(String object) {
      RECEIVED.add(object);
    }
  }

  @Nested
  class An_input {

    @Test
    void goes_to_a_component_of_a_record() throws Exception {
      run(Inputs.class, "record");

      assertThat(RECEIVED)
          .containsExactly(
              new Order("Printer", Priority.HIGH, "a@b.c", LocalDate.of(2026, 12, 31)),
              "T1",
              "Fx1");
    }

    @Test
    void goes_to_the_parameter_with_its_name() throws Exception {
      run(Inputs.class, "values");

      assertThat(RECEIVED)
          .containsExactly(
              "Printer",
              Priority.HIGH,
              "a@b.c",
              LocalDate.of(2026, 12, 31),
              LocalTime.of(8, 30),
              Instant.ofEpochSecond(1767225600),
              Set.of(Priority.LOW, Priority.HIGH),
              3);
    }

    @Test
    void can_be_a_list() throws Exception {
      run(Inputs.class, "lists");

      assertThat(RECEIVED)
          .containsExactly(
              List.of(LocalDate.of(2026, 12, 31), LocalDate.of(2027, 1, 1)),
              Set.of(LocalTime.of(8, 30)),
              List.of(Instant.ofEpochSecond(1767225600)),
              List.of("LOW", "HIGH"),
              "LOW,HIGH");
    }

    @Test
    void can_become_a_record_of_its_own() throws Exception {
      run(Inputs.class, "converted");

      assertThat(RECEIVED).hasToString("[Email[value=a@b.c]]");
    }

    @Test
    void is_null_or_zero_when_slack_leaves_it_out() throws Exception {
      run(Inputs.class, "nothing");

      assertThat(RECEIVED).containsExactly(null, null, null, 0);
    }

    @Test
    void does_not_replace_the_event_itself() throws Exception {
      run(Inputs.class, "event");

      assertThat(RECEIVED).containsExactly(true);
    }

    @ParameterizedTest
    @CsvSource({
      "misspelled, No input for 'titel'. The function has these: [title",
      "misnamed, No input for 'Title'. The function has these: [title",
      "unreadable, The input for 'object' has a type that Slack's SDK cannot read."
    })
    void that_cannot_be_read_fails_the_step(String callbackId, String message) throws Exception {
      run(Inputs.class, callbackId);

      assertThat(RECEIVED).isEmpty();
      assertThat(calls)
          .singleElement()
          .satisfies(
              call -> {
                assertThat(call)
                    .containsEntry("method", "functions.completeError")
                    .containsEntry("function_execution_id", "Fx1");
                assertThat(call.get("error")).startsWith(message);
              });
    }

    @Test
    void may_be_missing_from_the_event_altogether() throws Exception {
      dispatch(
          Inputs.class,
          """
          {"type":"function_executed","function":{"callback_id":"misspelled"},\
          "function_execution_id":"Fx1"}""");

      assertThat(calls)
          .singleElement()
          .satisfies(call -> assertThat(call.get("error")).contains("The function has these: []"));
    }
  }

  record Created(
      String ticketId, Priority priority, Instant createdAt, Boolean isNew, String note) {}

  record Misspelled(String tiketId) {}

  @SlackController
  static class Outputs {
    @Function("record")
    Created asRecord() {
      return new Created("T-1", Priority.HIGH, Instant.ofEpochSecond(1767225600), true, null);
    }

    @Function("map")
    Map<String, Object> asMap() {
      return Map.of("ids", List.of(1, LocalDate.of(2026, 12, 31), Map.of(Priority.LOW, 2.5)));
    }

    @Function("nothing")
    Created nothing() {
      return null;
    }

    @Function("void")
    void returnsNothing() {
      RECEIVED.add("called");
    }

    @Function(value = "later", completesLater = true)
    void later() {
      RECEIVED.add("called");
    }

    @Function("misspelled")
    Misspelled misspelled() {
      return new Misspelled("T-1");
    }
  }

  @Nested
  class The_returned_value {

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = {
          "record | {\"ticket_id\":\"T-1\",\"priority\":\"HIGH\",\"created_at\":1767225600,\"is_new\":true}",
          "map | {\"ids\":[1,\"2026-12-31\",{\"LOW\":2.5}]}",
          "nothing | {}",
          "void | {}"
        })
    void completes_the_step(String callbackId, String outputs) throws Exception {
      run(Outputs.class, callbackId);

      assertThat(calls)
          .containsExactly(
              Map.of(
                  "method", "functions.completeSuccess",
                  "function_execution_id", "Fx1",
                  "outputs", outputs));
    }

    @Test
    void is_not_there_yet_when_the_step_completes_later() throws Exception {
      run(Outputs.class, "later");

      assertThat(RECEIVED).containsExactly("called");
      assertThat(calls).isEmpty();
    }

    @Test
    void has_to_match_the_declared_outputs() throws Exception {
      run(Outputs.class, "misspelled");

      assertThat(calls)
          .singleElement()
          .satisfies(
              call ->
                  assertThat(call.get("error"))
                      .startsWith("No output for 'tiketId'. The function has these: ["));
    }

    @Test
    void can_be_for_a_function_that_declares_no_outputs() throws Exception {
      dispatch(
          Outputs.class,
          """
          {"type":"function_executed","function":{"callback_id":"misspelled"},\
          "function_execution_id":"Fx1"}""");

      assertThat(calls)
          .singleElement()
          .satisfies(call -> assertThat(call.get("error")).contains("The function has these: []"));
    }

    @Test
    void fails_the_step_when_slack_rejects_it() throws Exception {
      answers.put("functions.completeSuccess", "{\"ok\": false, \"error\": \"bad_outputs\"}");

      run(Outputs.class, "map");

      assertThat(calls)
          .extracting(call -> call.get("method"))
          .containsExactly("functions.completeSuccess", "functions.completeError");
      assertThat(calls.getLast())
          .containsEntry("error", "Slack rejected the outputs [ids]: bad_outputs");
    }
  }

  @SlackController
  static class Failures {
    @Function("checked")
    void checked() throws Exception {
      throw new ReflectiveOperationException("checked");
    }

    @Function("io")
    void io() throws IOException {
      throw new FileNotFoundException("io");
    }

    @Function("error")
    void error() {
      throw new NoClassDefFoundError("error");
    }

    @Function("explained")
    void explained() {
      throw new FunctionFailedException("There is no such project", new IOException("secret"));
    }
  }

  @Nested
  class An_exception {

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = {
          "checked | Something went wrong. The application's log has the details.",
          "io | Something went wrong. The application's log has the details.",
          "error | Something went wrong. The application's log has the details.",
          "explained | There is no such project"
        })
    void fails_the_step(String callbackId, String error) throws Exception {
      run(Failures.class, callbackId);

      assertThat(calls)
          .containsExactly(
              Map.of(
                  "method", "functions.completeError",
                  "function_execution_id", "Fx1",
                  "error", error));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"ok\": false, \"error\": \"not_authed\"}", ""})
    void is_only_logged_when_slack_cannot_be_told(String answer) throws Exception {
      answers.put("functions.completeError", answer);

      run(Failures.class, "io");

      assertThat(calls).hasSize(1);
    }
  }

  @SlackController
  static class Patterns {
    @Function(pattern = "create-.*")
    void any(FunctionExecutedEvent event) {
      RECEIVED.add("any " + event.getFunction().getCallbackId());
    }

    @Function("create-ticket")
    void ticket() {
      RECEIVED.add("ticket");
    }
  }

  @Test
  void a_function_can_have_a_pattern() throws Exception {
    run(Patterns.class, "create-order");
    run(Patterns.class, "create-ticket");

    assertThat(RECEIVED).containsExactly("any create-order", "ticket");
  }

  @SlackController
  static class TextOutput {
    @Function("text")
    String text() {
      return "text";
    }
  }

  @SlackController
  static class OutputsLater {
    @Function(value = "later", completesLater = true)
    Map<String, Object> later() {
      return Map.of();
    }
  }

  @SlackController
  static class UserOfAStep {
    @Function("user")
    void step(@UserId String user) {
      RECEIVED.add(user);
    }
  }

  @SlackController
  static class ChannelOfAStep {
    @Event(FunctionExecutedEvent.class)
    void step(@ChannelId String channel) {
      RECEIVED.add(channel);
    }
  }

  @SlackController
  static class ObjectInput {
    @Function("object")
    void object(@FunctionInput("x") EventRequest request) {
      RECEIVED.add(request);
    }
  }

  @SlackController
  static class InputOfACommand {
    @SlashCommand("/x")
    void command(@FunctionInput("x") String x) {
      RECEIVED.add(x);
    }
  }

  @SlackController
  static class WithEvent {
    @Event(FunctionExecutedEvent.class)
    void event() {
      RECEIVED.add("event");
    }

    @Function("function")
    void function() {
      RECEIVED.add("function");
    }
  }

  @SlackController
  static class OnlyEvent {
    @Event(FunctionExecutedEvent.class)
    void event() {
      RECEIVED.add("event");
    }
  }

  @Test
  void an_event_handler_can_take_the_place_of_functions() throws Exception {
    run(OnlyEvent.class, "anything");

    assertThat(RECEIVED).containsExactly("event");
  }

  @ParameterizedTest
  @CsvSource({
    "TextOutput, returns its outputs as a record or a Map",
    "OutputsLater, its @Function completes later",
    "UserOfAStep, Slack does not send it to a workflow function",
    "ChannelOfAStep, Slack does not send it to a workflow function",
    "ObjectInput, a type Spring can convert an input to",
    "InputOfACommand, @FunctionInput",
    "WithEvent, @Event(FunctionExecutedEvent.class)"
  })
  void a_mistake_stops_startup(String controller, String message) throws Exception {
    var type = Class.forName(getClass().getName() + "$" + controller);

    assertThatThrownBy(() -> app(type)).hasMessageContaining(message);
  }

  private void run(Class<?> controller, String callbackId) throws Exception {
    dispatch(
        controller,
        """
        {"type":"function_executed","function":{"callback_id":"%s",
        "input_parameters":[{"name":"title"},{"name":"optional"},{"name":"due_optional"},
          {"name":"later"},{"name":"number"}],
        "output_parameters":[{"name":"ticket_id"},{"name":"priority"},{"name":"created_at"},
          {"name":"is_new"},{"name":"note"}]},
        "inputs":{"title":"Printer","priority":"HIGH","e-mail address":"a@b.c",
          "due_date":"2026-12-31","start_time":"08:30","sent_at":1767225600,
          "several":["LOW","HIGH"],"days":["2026-12-31","2027-01-01"],"times":["08:30"],
          "instants":[1767225600],"count":3,"object":{"a":1}},
        "function_execution_id":"Fx1"}"""
            .formatted(callbackId));
  }

  private void dispatch(Class<?> controller, String event) throws Exception {
    var request =
        new EventRequest(
            "{\"type\":\"event_callback\",\"team_id\":\"T1\",\"event\":" + event + "}",
            new RequestHeaders(Map.of()));
    var app = app(controller);
    request.getContext().setSlack(app.slack());
    assertThat(app.run(request).getStatusCode()).isEqualTo(200);
  }

  private App app(Class<?> controller) {
    var config = new SlackConfig();
    config.setMethodsEndpointUrlPrefix("http://localhost:" + slack.getAddress().getPort() + "/");
    var app =
        new App(
            AppConfig.builder()
                .slack(Slack.getInstance(config))
                .singleTeamBotToken("xoxb-test")
                .signingSecret("test")
                .build(),
            new ArrayList<>());
    try (var context = new AnnotationConfigApplicationContext(controller)) {
      new AnnotationDrivenAppCustomizer(
              context,
              new MethodBindingFactory(
                  new ParameterBindingFactory(DefaultConversionService.getSharedInstance())),
              Runnable::run)
          .customize(app);
    }
    return app;
  }
}
