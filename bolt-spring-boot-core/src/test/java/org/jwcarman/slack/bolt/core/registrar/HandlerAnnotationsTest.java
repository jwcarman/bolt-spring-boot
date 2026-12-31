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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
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
import org.jwcarman.slack.bolt.annotation.bind.UserId;
import org.jwcarman.slack.bolt.core.TestRequests;
import org.jwcarman.slack.bolt.core.method.MethodBindingFactory;
import org.jwcarman.slack.bolt.core.parameter.ParameterBindingFactory;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.convert.support.DefaultConversionService;

import com.slack.api.bolt.App;
import com.slack.api.bolt.AppConfig;
import com.slack.api.bolt.request.Request;
import com.slack.api.bolt.request.RequestHeaders;
import com.slack.api.bolt.request.builtin.EventRequest;
import com.slack.api.model.event.AppMentionEvent;

/** Every handler annotation receives the request it is for, through Bolt's own dispatch. */
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class HandlerAnnotationsTest {

  static class Received {
    final List<String> received = new ArrayList<>();
  }

  @SlackController
  static class EveryHandler extends Received {
    @SlashCommand("/run")
    void slashCommand(@UserId String user) {
      received.add("SlashCommand " + user);
    }

    @BlockAction("run")
    void blockAction(@UserId String user) {
      received.add("BlockAction " + user);
    }

    @BlockSuggestion("run")
    void blockSuggestion(@UserId String user) {
      received.add("BlockSuggestion " + user);
    }

    @GlobalShortcut("run")
    void globalShortcut(@UserId String user) {
      received.add("GlobalShortcut " + user);
    }

    @MessageShortcut("run")
    void messageShortcut(@UserId String user) {
      received.add("MessageShortcut " + user);
    }

    @ViewSubmission("run")
    void viewSubmission(@UserId String user) {
      received.add("ViewSubmission " + user);
    }

    @ViewClosed("run")
    void viewClosed(@UserId String user) {
      received.add("ViewClosed " + user);
    }

    @DialogSubmission("run")
    void dialogSubmission(@UserId String user) {
      received.add("DialogSubmission " + user);
    }

    @DialogSuggestion("run")
    void dialogSuggestion(@UserId String user) {
      received.add("DialogSuggestion " + user);
    }

    @DialogCancellation("run")
    void dialogCancellation(@UserId String user) {
      received.add("DialogCancellation " + user);
    }

    @AttachmentAction("run")
    void attachmentAction(@UserId String user) {
      received.add("AttachmentAction " + user);
    }

    @Event(AppMentionEvent.class)
    void event(@UserId String user) {
      received.add("Event " + user);
    }

    @Message("run")
    void message(@UserId String user) {
      received.add("Message " + user);
    }
  }

  @SlackController
  static class EveryPatternHandler extends Received {
    @SlashCommand(pattern = "/r.n")
    void slashCommand(@UserId String user) {
      received.add("SlashCommand " + user);
    }

    @BlockAction(pattern = "r.n")
    void blockAction(@UserId String user) {
      received.add("BlockAction " + user);
    }

    @BlockSuggestion(pattern = "r.n")
    void blockSuggestion(@UserId String user) {
      received.add("BlockSuggestion " + user);
    }

    @GlobalShortcut(pattern = "r.n")
    void globalShortcut(@UserId String user) {
      received.add("GlobalShortcut " + user);
    }

    @MessageShortcut(pattern = "r.n")
    void messageShortcut(@UserId String user) {
      received.add("MessageShortcut " + user);
    }

    @ViewSubmission(pattern = "r.n")
    void viewSubmission(@UserId String user) {
      received.add("ViewSubmission " + user);
    }

    @ViewClosed(pattern = "r.n")
    void viewClosed(@UserId String user) {
      received.add("ViewClosed " + user);
    }

    @DialogSubmission(pattern = "r.n")
    void dialogSubmission(@UserId String user) {
      received.add("DialogSubmission " + user);
    }

    @DialogSuggestion(pattern = "r.n")
    void dialogSuggestion(@UserId String user) {
      received.add("DialogSuggestion " + user);
    }

    @DialogCancellation(pattern = "r.n")
    void dialogCancellation(@UserId String user) {
      received.add("DialogCancellation " + user);
    }

    @AttachmentAction(pattern = "r.n")
    void attachmentAction(@UserId String user) {
      received.add("AttachmentAction " + user);
    }

    @Event(AppMentionEvent.class)
    void event(@UserId String user) {
      received.add("Event " + user);
    }

    @Message("run")
    void message(@UserId String user) {
      received.add("Message " + user);
    }
  }

  static Stream<Arguments> requests() {
    return Stream.of(
        Arguments.of("SlashCommand", TestRequests.slashCommand("command=/run&user_id=U1")),
        Arguments.of(
            "BlockAction", TestRequests.blockAction(json("\"actions\":[{\"action_id\":\"run\"}]"))),
        Arguments.of(
            "BlockSuggestion", TestRequests.blockSuggestion(json("\"action_id\":\"run\""))),
        Arguments.of(
            "GlobalShortcut", TestRequests.globalShortcut(json("\"callback_id\":\"run\""))),
        Arguments.of(
            "MessageShortcut", TestRequests.messageShortcut(json("\"callback_id\":\"run\""))),
        Arguments.of(
            "ViewSubmission",
            TestRequests.viewSubmission(json("\"view\":{\"callback_id\":\"run\"}"))),
        Arguments.of(
            "ViewClosed", TestRequests.viewClosed(json("\"view\":{\"callback_id\":\"run\"}"))),
        Arguments.of(
            "DialogSubmission", TestRequests.dialogSubmission(json("\"callback_id\":\"run\""))),
        Arguments.of(
            "DialogSuggestion", TestRequests.dialogSuggestion(json("\"callback_id\":\"run\""))),
        Arguments.of(
            "DialogCancellation", TestRequests.dialogCancellation(json("\"callback_id\":\"run\""))),
        Arguments.of(
            "AttachmentAction",
            TestRequests.attachmentAction(
                json("\"callback_id\":\"run\",\"actions\":[{\"name\":\"a\"}]"))),
        Arguments.of("Event", event("app_mention")),
        Arguments.of("Message", event("message")));
  }

  @ParameterizedTest(name = "@{0}")
  @MethodSource("requests")
  void is_called_with_its_request(String annotation, Request<?> request) throws Exception {
    assertCalled(new EveryHandler(), annotation, request);
  }

  @ParameterizedTest(name = "@{0}")
  @MethodSource("requests")
  void is_called_for_an_id_that_matches_its_pattern(String annotation, Request<?> request)
      throws Exception {
    assertCalled(new EveryPatternHandler(), annotation, request);
  }

  private static void assertCalled(Received handlers, String annotation, Request<?> request)
      throws Exception {
    var app =
        new App(
            AppConfig.builder().singleTeamBotToken("xoxb-test").signingSecret("test").build(),
            new ArrayList<>());
    try (var context = new AnnotationConfigApplicationContext()) {
      context.getBeanFactory().registerSingleton("handlers", handlers);
      context.refresh();
      new AnnotationDrivenAppCustomizer(
              context,
              new MethodBindingFactory(
                  new ParameterBindingFactory(DefaultConversionService.getSharedInstance())),
              Runnable::run)
          .customize(app);
    }

    var response = app.run(request);

    assertThat(response.getStatusCode()).isEqualTo(200);
    assertThat(handlers.received).containsExactly(annotation + " U1");
  }

  private static String json(String fields) {
    return "{\"user\":{\"id\":\"U1\"},\"team\":{\"id\":\"T1\"}," + fields + "}";
  }

  private static Request<?> event(String type) {
    return new EventRequest(
        """
        {"type":"event_callback","team_id":"T1","event":{"type":"%s","text":"run",\
        "channel":"C1","user":"U1","ts":"1.1"}}"""
            .formatted(type),
        new RequestHeaders(Map.of()));
  }
}
