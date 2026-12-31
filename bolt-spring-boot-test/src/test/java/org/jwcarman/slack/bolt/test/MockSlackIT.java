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

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.jwcarman.slack.bolt.annotation.BlockAction;
import org.jwcarman.slack.bolt.annotation.Event;
import org.jwcarman.slack.bolt.annotation.GlobalShortcut;
import org.jwcarman.slack.bolt.annotation.Message;
import org.jwcarman.slack.bolt.annotation.MessageShortcut;
import org.jwcarman.slack.bolt.annotation.SlackController;
import org.jwcarman.slack.bolt.annotation.SlashCommand;
import org.jwcarman.slack.bolt.annotation.ViewClosed;
import org.jwcarman.slack.bolt.annotation.ViewSubmission;
import org.jwcarman.slack.bolt.annotation.bind.ActionValue;
import org.jwcarman.slack.bolt.annotation.bind.Block;
import org.jwcarman.slack.bolt.annotation.bind.ChannelId;
import org.jwcarman.slack.bolt.annotation.bind.CommandText;
import org.jwcarman.slack.bolt.annotation.bind.MessageText;
import org.jwcarman.slack.bolt.annotation.bind.TeamId;
import org.jwcarman.slack.bolt.annotation.bind.TriggerId;
import org.jwcarman.slack.bolt.annotation.bind.UserId;
import org.jwcarman.slack.bolt.annotation.bind.UserName;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.annotation.Import;

import com.slack.api.bolt.context.Context;
import com.slack.api.bolt.context.builtin.SlashCommandContext;
import com.slack.api.methods.SlackApiException;
import com.slack.api.model.event.AppMentionEvent;
import com.slack.api.model.event.ReactionAddedEvent;

/** An application under test, with a handler for each kind of request. */
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@AutoConfigureMockSlack
@SpringBootTest(
    classes = MockSlackIT.Application.class,
    webEnvironment = WebEnvironment.RANDOM_PORT,
    properties = {
      "server.servlet.context-path=/tools",
      "slack.events-path=/from-slack",
      "slack.signing-secret=secret",
      "slack.bot-token=xoxb-test"
    })
class MockSlackIT {

  @EnableAutoConfiguration
  @Import(Handlers.class)
  static class Application {}

  record Comments(String comments) {}

  /** Each handler says what it received in a message to the channel {@code log}. */
  @SlackController
  static class Handlers {

    @SlashCommand("/who")
    String who(
        @UserId String user,
        @UserName String name,
        @TeamId String team,
        @ChannelId String channel,
        @TriggerId String trigger,
        @CommandText String text) {
      return String.join(" ", user, name, team, channel, trigger, text);
    }

    @SlashCommand("/later")
    void later(SlashCommandContext context) throws IOException {
      context.respond("done & dusted");
    }

    @SlashCommand("/workspace")
    String workspace(SlashCommandContext context) {
      return "bot of " + context.getTeamId();
    }

    @SlashCommand("/post")
    String post(SlashCommandContext context) throws IOException, SlackApiException {
      return "error: " + context.say("posted").getError();
    }

    @Message(".*lunch.*")
    void message(@UserId String user, @MessageText String text, Context context)
        throws IOException, SlackApiException {
      log(context, user + " said " + text);
    }

    @Event(AppMentionEvent.class)
    void mention(@ChannelId String channel, @MessageText String text, Context context)
        throws IOException, SlackApiException {
      log(context, "mentioned in " + channel + ": " + text);
    }

    @Event(ReactionAddedEvent.class)
    void reaction(@TeamId String team, Context context) throws IOException, SlackApiException {
      log(context, "reaction in " + team);
    }

    @BlockAction("vote")
    void vote(@UserName String name, @ActionValue String value, Context context)
        throws IOException, SlackApiException {
      log(context, name + " voted " + value);
    }

    @GlobalShortcut("open")
    void open(@TriggerId String trigger, Context context) throws IOException, SlackApiException {
      log(context, "opened by " + trigger);
    }

    @MessageShortcut("save")
    void save(@ChannelId String channel, Context context) throws IOException, SlackApiException {
      log(context, "saved from " + channel);
    }

    @ViewSubmission("form")
    void submitted(@Block("feedback") Comments feedback, Context context)
        throws IOException, SlackApiException {
      log(context, "submitted " + feedback.comments());
    }

    @ViewClosed("form")
    void closed(@UserId String user, Context context) throws IOException, SlackApiException {
      log(context, "closed by " + user);
    }

    private static void log(Context context, String text) throws IOException, SlackApiException {
      context.client().chatPostMessage(request -> request.channel("log").text(text));
    }
  }

  @Autowired private SlackSender sender;
  @Autowired private MockSlack slack;

  @Test
  void a_command_comes_from_the_default_user() {
    var reply = sender.command("/who", "a & b = c");

    assertThat(reply.status()).isEqualTo(200);
    assertThat(reply.body()).contains("U1 user T1 C1 trigger-1 a").contains("b", "c");
  }

  @Test
  void a_command_can_come_from_someone_and_somewhere_else() {
    var reply = sender.asUser("U2", "ann").inTeam("T2").inChannel("C2").command("/who", "x");

    assertThat(reply.body()).contains("U2 ann T2 C2 trigger-1 x");
    assertThat(sender.command("/who", "x").body()).contains("U1 user T1 C1");
  }

  @Test
  void a_command_without_a_handler_is_not_found() {
    assertThat(sender.command("/unknown").status()).isEqualTo(404);
  }

  @Test
  void a_reply_to_the_response_URL_is_recorded() {
    assertThat(sender.command("/later").body()).isEmpty();

    assertThat(slack.calls())
        .singleElement()
        .satisfies(
            call -> {
              assertThat(call.method()).isEqualTo(MockSlack.RESPONSE_URL);
              assertThat(call.token()).isNull();
              assertThat(call.parameter("text")).isEqualTo("done & dusted");
            });
  }

  @Test
  void a_token_without_a_workspace_belongs_to_the_default_one() {
    assertThat(sender.command("/workspace").body()).contains("bot of T1");
  }

  @Test
  void a_call_is_recorded_with_its_token_and_parameters() {
    sender.command("/post");

    assertThat(slack.calls("chat.postMessage"))
        .singleElement()
        .satisfies(
            call -> {
              assertThat(call.token()).isEqualTo("xoxb-test");
              assertThat(call.parameter("channel")).isEqualTo("C1");
              assertThat(call.parameter("text")).isEqualTo("posted");
              assertThat(call.parameter("thread_ts")).isNull();
            });
    assertThat(slack.calls("views.open")).isEmpty();
  }

  @Test
  void a_method_can_answer_with_an_error() {
    slack.answer(
        "chat.postMessage",
        """
        {"ok": false, "error": "not_in_channel"}""");

    assertThat(sender.command("/post").body()).contains("error: not_in_channel");
  }

  @RepeatedTest(2)
  void every_test_starts_without_calls_and_answers() {
    assertThat(slack.calls()).isEmpty();
    assertThat(sender.command("/post").body()).contains("error: null");
    slack.answer("chat.postMessage", "{\"ok\": false, \"error\": \"left over\"}");
  }

  @Test
  void a_message_reaches_its_handler() {
    assertThat(sender.message("time for lunch").status()).isEqualTo(200);

    assertLogged("U1 said time for lunch");
  }

  @Test
  void a_mention_reaches_its_handler() {
    sender.inChannel("C3").mention("hi");

    assertLogged("mentioned in C3: hi");
  }

  @Test
  void any_event_reaches_its_handler() {
    sender.event(
        """
        {"type": "reaction_added", "user": "U1", "reaction": "eyes",
         "item": {"type": "message", "channel": "C1", "ts": "1.1"}}
        """);

    assertLogged("reaction in T1");
  }

  @Test
  void a_click_reaches_its_handler() {
    sender.clickButton("vote", "yes");

    assertLogged("user voted yes");
  }

  @Test
  void a_global_shortcut_reaches_its_handler() {
    sender.globalShortcut("open");

    assertLogged("opened by trigger-1");
  }

  @Test
  void a_message_shortcut_reaches_its_handler() {
    sender.messageShortcut("save", "a message");

    assertLogged("saved from C1");
  }

  @Test
  void a_submitted_modal_reaches_its_handler() {
    var reply =
        sender.submitView(
            "form",
            """
            {"feedback": {"comments": {"type": "plain_text_input", "value": "Great!"}}}""");

    assertThat(reply).isEqualTo(new SlackReply(200, ""));
    assertLogged("submitted Great!");
  }

  @Test
  void any_interaction_reaches_its_handler() {
    sender.interaction(
        """
        {"type": "view_closed", "user": {"id": "U9"},
         "view": {"type": "modal", "callback_id": "form"}}
        """);

    assertLogged("closed by U9");
  }

  private void assertLogged(String text) {
    assertThat(slack.calls("chat.postMessage"))
        .singleElement()
        .extracting(call -> call.parameter("text"))
        .isEqualTo(text);
  }
}
