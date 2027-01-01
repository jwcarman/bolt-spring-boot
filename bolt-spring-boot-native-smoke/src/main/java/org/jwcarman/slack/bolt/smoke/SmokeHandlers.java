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
package org.jwcarman.slack.bolt.smoke;

import static com.slack.api.model.block.Blocks.asBlocks;
import static com.slack.api.model.block.Blocks.input;
import static com.slack.api.model.block.composition.BlockCompositions.plainText;
import static com.slack.api.model.block.element.BlockElements.plainTextInput;
import static com.slack.api.model.view.Views.view;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Map;

import org.jwcarman.slack.bolt.annotation.BlockAction;
import org.jwcarman.slack.bolt.annotation.Event;
import org.jwcarman.slack.bolt.annotation.Function;
import org.jwcarman.slack.bolt.annotation.GlobalShortcut;
import org.jwcarman.slack.bolt.annotation.Message;
import org.jwcarman.slack.bolt.annotation.MessageShortcut;
import org.jwcarman.slack.bolt.annotation.SlackController;
import org.jwcarman.slack.bolt.annotation.SlashCommand;
import org.jwcarman.slack.bolt.annotation.ViewSubmission;
import org.jwcarman.slack.bolt.annotation.bind.ActionId;
import org.jwcarman.slack.bolt.annotation.bind.ActionValue;
import org.jwcarman.slack.bolt.annotation.bind.Block;
import org.jwcarman.slack.bolt.annotation.bind.MessageText;
import org.jwcarman.slack.bolt.annotation.bind.TeamId;
import org.jwcarman.slack.bolt.annotation.bind.TriggerId;
import org.jwcarman.slack.bolt.annotation.bind.UserId;

import com.slack.api.bolt.context.Context;
import com.slack.api.bolt.context.builtin.ActionContext;
import com.slack.api.bolt.context.builtin.EventContext;
import com.slack.api.methods.SlackApiException;
import com.slack.api.model.event.AppMentionEvent;
import com.slack.api.model.event.ReactionAddedEvent;

/** Each kind of handler, with what a native image has to know about: records and JSON. */
@SlackController
class SmokeHandlers {

  enum Priority {
    LOW,
    HIGH
  }

  record Ticket(
      String title,
      @Block("priority-block") Priority priority,
      @ActionId("due-date") LocalDate due) {}

  record Hours(LocalTime from, LocalTime to) {}

  record Status(String state, Detail detail) {}

  record Detail(int open) {}

  record Order(String item, Priority priority) {}

  record Receipt(String orderId, Priority priority) {}

  @SlashCommand("/where")
  String where(@TeamId String team) {
    return "You are in " + team;
  }

  @BlockAction("respond")
  void respond(@ActionValue String value, ActionContext context) throws IOException {
    context.respond("You chose " + value);
  }

  @BlockAction(pattern = "approve-.*")
  void approve(@ActionValue String value, ActionContext context) throws IOException {
    context.respond("Approved " + value);
  }

  @BlockAction("status")
  Status status() {
    return new Status("fine", new Detail(7));
  }

  @GlobalShortcut("new-ticket")
  void open(@TriggerId String trigger, Context context) throws IOException, SlackApiException {
    var opened =
        context
            .client()
            .viewsOpen(
                request ->
                    request
                        .triggerId(trigger)
                        .view(
                            view(
                                modal ->
                                    modal
                                        .type("modal")
                                        .callbackId("ticket")
                                        .blocks(
                                            asBlocks(
                                                input(
                                                    block ->
                                                        block
                                                            .blockId("title")
                                                            .label(plainText("Title"))
                                                            .element(
                                                                plainTextInput(
                                                                    title ->
                                                                        title.actionId(
                                                                            "title")))))))));
    say(context, "Opened " + opened.getView().getId());
  }

  @MessageShortcut("quote")
  void quote(@TeamId String team, Context context) throws IOException, SlackApiException {
    say(context, "Quoted in " + team);
  }

  @ViewSubmission("ticket")
  void ticket(Ticket ticket, @Block("hours") Hours hours, Context context)
      throws IOException, SlackApiException {
    say(
        context,
        "%s is %s, due %s from %s to %s"
            .formatted(ticket.title(), ticket.priority(), ticket.due(), hours.from(), hours.to()));
  }

  @ViewSubmission("rename")
  void rename(String title, Priority priority, Context context)
      throws IOException, SlackApiException {
    say(context, "Renamed to " + title + " with priority " + priority);
  }

  @Function("place-order")
  Receipt placeOrder(Order order, @TeamId String team) {
    return new Receipt(team + "-" + order.item(), order.priority());
  }

  @Function("note-order")
  void noteOrder(String item, Priority priority, Context context)
      throws IOException, SlackApiException {
    say(context, "Noted " + item + " with priority " + priority);
  }

  @Function(value = "ask-first", completesLater = true)
  void askFirst(String item, Context context) throws IOException, SlackApiException {
    say(context, "May I order " + item + "?");
  }

  @BlockAction("allow")
  void allow(@UserId String user, ActionContext context) throws IOException, SlackApiException {
    context.complete(Map.of("allowed_by", user));
  }

  @Message("ping .*")
  void ping(@MessageText String text, EventContext context) throws IOException, SlackApiException {
    context.say("Heard " + text);
  }

  @Event(AppMentionEvent.class)
  void mention(@TeamId String team, EventContext context) throws IOException, SlackApiException {
    context.say("Mentioned in " + team);
  }

  @Event(ReactionAddedEvent.class)
  void reaction(ReactionAddedEvent event, EventContext context)
      throws IOException, SlackApiException {
    say(context, event.getReaction() + " in " + event.getItem().getChannel());
  }

  private static void say(Context context, String text) throws IOException, SlackApiException {
    context.client().chatPostMessage(message -> message.channel("log").text(text));
  }
}
