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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.jwcarman.slack.bolt.annotation.BlockAction;
import org.jwcarman.slack.bolt.annotation.Event;
import org.jwcarman.slack.bolt.annotation.SlackController;
import org.jwcarman.slack.bolt.annotation.SlashCommand;
import org.jwcarman.slack.bolt.annotation.ViewSubmission;
import org.jwcarman.slack.bolt.annotation.bind.Block;
import org.jwcarman.slack.bolt.annotation.bind.ChannelId;
import org.jwcarman.slack.bolt.annotation.bind.MessageText;
import org.jwcarman.slack.bolt.annotation.bind.TeamId;
import org.jwcarman.slack.bolt.annotation.bind.TriggerId;
import org.jwcarman.slack.bolt.annotation.bind.UserId;
import org.jwcarman.slack.bolt.autoconfigure.TestRequests;
import org.jwcarman.slack.bolt.autoconfigure.method.MethodBindingFactory;
import org.jwcarman.slack.bolt.autoconfigure.parameter.ParameterBindingFactory;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.convert.support.DefaultConversionService;

import com.slack.api.app_backend.events.payload.AppMentionPayload;
import com.slack.api.bolt.App;
import com.slack.api.bolt.AppConfig;
import com.slack.api.bolt.context.Context;
import com.slack.api.bolt.context.builtin.SlashCommandContext;
import com.slack.api.bolt.request.RequestHeaders;
import com.slack.api.bolt.request.builtin.EventRequest;
import com.slack.api.model.event.AppMentionEvent;
import com.slack.api.model.event.MessageEvent;
import com.slack.api.model.event.ReactionAddedEvent;

/** Which parameters a handler may declare, and what it gets for them. */
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class HandlerParametersTest {

  private static final List<Object> RECEIVED = new ArrayList<>();

  @BeforeEach
  void forget_earlier_calls() {
    RECEIVED.clear();
  }

  @SlackController
  static class ChannelOfAModal {
    @ViewSubmission("form")
    void submitted(@ChannelId String channel) {
      RECEIVED.add(channel);
    }
  }

  @SlackController
  static class TriggerOfAnEvent {
    @Event(AppMentionEvent.class)
    void mentioned(@TriggerId String trigger) {
      RECEIVED.add(trigger);
    }
  }

  @SlackController
  static class TextOfAReaction {
    @Event(ReactionAddedEvent.class)
    void reacted(@MessageText String text) {
      RECEIVED.add(text);
    }
  }

  record Form(String title) {}

  @SlackController
  static class BlockOfACommand {
    @SlashCommand("/form")
    void command(@Block("form") Form form) {
      RECEIVED.add(form);
    }
  }

  @SlackController
  static class NumericUser {
    @SlashCommand("/number")
    void command(@UserId int user) {
      RECEIVED.add(user);
    }
  }

  @SlackController
  static class NarrowPayload {
    @Event(AppMentionEvent.class)
    void mentioned(AppMentionPayload payload) {
      RECEIVED.add(payload);
    }
  }

  @SlackController
  static class AnyObject {
    @SlashCommand("/object")
    void command(Object something) {
      RECEIVED.add(something);
    }
  }

  @Nested
  class A_parameter_the_request_cannot_supply {

    @Test
    void stops_startup_for_a_channel_in_a_modal() {
      assertRejected(ChannelOfAModal.class, "@ChannelId", "ViewSubmissionRequest");
    }

    @Test
    void stops_startup_for_a_trigger_in_an_event() {
      assertRejected(TriggerOfAnEvent.class, "@TriggerId", "EventsApiPayload");
    }

    @Test
    void stops_startup_for_the_text_of_an_event_without_text() {
      assertRejected(TextOfAReaction.class, "@MessageText", "ReactionAddedEvent");
    }

    @Test
    void stops_startup_for_a_block_outside_a_modal() {
      assertRejected(BlockOfACommand.class, "@Block", "SlashCommandRequest");
    }

    @Test
    void stops_startup_for_a_type_that_cannot_hold_the_value() {
      assertRejected(NumericUser.class, "@UserId", "String");
    }

    @Test
    void stops_startup_for_a_subtype_of_the_request() {
      assertRejected(NarrowPayload.class, "AppMentionPayload");
    }

    @Test
    void stops_startup_for_a_plain_object() {
      assertRejected(AnyObject.class, "Object");
    }

    private void assertRejected(Class<?> controller, String... message) {
      assertThatThrownBy(() -> app(controller))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContainingAll(message);
    }
  }

  @SlackController
  static class BaseContext {
    @SlashCommand("/base")
    void command(Context context) {
      RECEIVED.add(context);
    }
  }

  @SlackController
  static class CharSequenceUser {
    @SlashCommand("/chars")
    void command(@UserId CharSequence user) {
      RECEIVED.add(user);
    }
  }

  @Nested
  class A_supertype {

    @Test
    void receives_the_context() throws Exception {
      app(BaseContext.class).run(TestRequests.slashCommand("command=/base"));

      assertThat(RECEIVED).singleElement().isInstanceOf(SlashCommandContext.class);
    }

    @Test
    void receives_an_annotated_value() throws Exception {
      app(CharSequenceUser.class).run(TestRequests.slashCommand("command=/chars&user_id=U1"));

      assertThat(RECEIVED).containsExactly("U1");
    }
  }

  @SlackController
  static class Mentions {
    @Event(AppMentionEvent.class)
    void mentioned(@UserId String user, @TeamId String team, @ChannelId String channel) {
      RECEIVED.addAll(List.of(user, team, channel));
    }
  }

  @SlackController
  static class TextOfEvents {
    @Event(AppMentionEvent.class)
    void mentioned(@MessageText String text) {
      RECEIVED.add("mention " + text);
    }

    @Event(MessageEvent.class)
    void said(@MessageText String text) {
      RECEIVED.add("message " + text);
    }
  }

  @Nested
  class An_event_handler {

    @Test
    void receives_the_text_of_a_mention_and_of_a_message() throws Exception {
      var app = app(TextOfEvents.class);

      app.run(event("app_mention"));
      app.run(event("message"));

      assertThat(RECEIVED).containsExactly("mention hi", "message hi");
    }

    @Test
    void receives_the_user_team_and_channel() throws Exception {
      app(Mentions.class).run(event("app_mention"));

      assertThat(RECEIVED).containsExactly("U1", "T1", "C1");
    }
  }

  @SlackController
  static class ButtonInAModal {
    @BlockAction("button")
    void clicked(@ChannelId String channel, @TeamId String team) {
      RECEIVED.add(channel);
      RECEIVED.add(team);
    }
  }

  @Nested
  class A_part_missing_from_the_request {

    @Test
    void is_null() throws Exception {
      app(ButtonInAModal.class)
          .run(
              TestRequests.blockAction(
                  """
                  {"type":"block_actions","user":{"id":"U1"},"view":{"id":"V1"},\
                  "actions":[{"action_id":"button","type":"button"}]}"""));

      assertThat(RECEIVED).containsExactly(null, null);
    }
  }

  private static EventRequest event(String type) {
    return new EventRequest(
        """
        {"type":"event_callback","team_id":"T1","event":{"type":"%s",\
        "text":"hi","channel":"C1","user":"U1","ts":"1.1"}}"""
            .formatted(type),
        new RequestHeaders(Map.of()));
  }

  private static App app(Class<?> controller) {
    var app =
        new App(
            AppConfig.builder().singleTeamBotToken("xoxb-test").signingSecret("test").build(),
            new ArrayList<>());
    try (var context = new AnnotationConfigApplicationContext(controller)) {
      new AnnotationDrivenAppCustomizer(
              context,
              new MethodBindingFactory(
                  new ParameterBindingFactory(DefaultConversionService.getSharedInstance())))
          .customize(app);
    }
    return app;
  }
}
