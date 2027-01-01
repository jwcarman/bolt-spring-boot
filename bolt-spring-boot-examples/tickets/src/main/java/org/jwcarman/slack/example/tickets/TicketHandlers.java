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
package org.jwcarman.slack.example.tickets;

import java.io.IOException;
import java.util.Map;

import org.jwcarman.slack.bolt.annotation.BlockAction;
import org.jwcarman.slack.bolt.annotation.SlackController;
import org.jwcarman.slack.bolt.annotation.SlashCommand;
import org.jwcarman.slack.bolt.annotation.ViewSubmission;
import org.jwcarman.slack.bolt.annotation.bind.ActionValue;
import org.jwcarman.slack.bolt.annotation.bind.CommandText;
import org.jwcarman.slack.bolt.annotation.bind.TriggerId;
import org.jwcarman.slack.bolt.annotation.bind.UserId;
import org.springframework.beans.factory.annotation.Value;

import com.slack.api.bolt.context.builtin.ActionContext;
import com.slack.api.bolt.context.builtin.SlashCommandContext;
import com.slack.api.bolt.context.builtin.ViewSubmissionContext;
import com.slack.api.bolt.response.Response;
import com.slack.api.methods.SlackApiException;

/** Opens tickets from a form, posts them to a channel, and lets one person claim each. */
@SlackController
public class TicketHandlers {

  private final Tickets tickets;
  private final String channel;

  public TicketHandlers(Tickets tickets, @Value("${tickets.channel}") String channel) {
    this.tickets = tickets;
    this.channel = channel;
  }

  @SlashCommand("/ticket")
  public Response openForm(
      @TriggerId String triggerId, @CommandText String title, SlashCommandContext context)
      throws IOException, SlackApiException {
    var opened =
        context
            .client()
            .viewsOpen(request -> request.triggerId(triggerId).view(TicketBlocks.form(title)));
    return opened.isOk()
        ? context.ack()
        : context.ack("Sorry, the form didn't open: " + opened.getError());
  }

  public record TicketForm(String title, Ticket.Priority priority) {}

  @ViewSubmission("create-ticket")
  public Response create(@UserId String userId, TicketForm form, ViewSubmissionContext context)
      throws IOException, SlackApiException {
    var opened = tickets.open(form.title(), form.priority(), userId);
    if (opened.isEmpty()) {
      return context.ackWithErrors(
          Map.of("title", "There is already an open ticket with this title"));
    }
    var ticket = opened.get();
    var posted =
        context
            .client()
            .chatPostMessage(
                message ->
                    message.channel(channel).text("New ticket").blocks(TicketBlocks.open(ticket)));
    if (!posted.isOk()) {
      tickets.discard(ticket);
      return context.ackWithErrors(
          Map.of("title", "Couldn't post the ticket: " + posted.getError()));
    }
    return context.ack();
  }

  @BlockAction("claim")
  public void claim(@UserId String userId, @ActionValue String ticketId, ActionContext context)
      throws IOException {
    var ticket = tickets.claim(ticketId, userId);
    if (ticket.isEmpty()) {
      context.respond("That ticket no longer exists.");
      return;
    }
    context.respond(
        message ->
            message
                .replaceOriginal(true)
                .text("Ticket claimed")
                .blocks(TicketBlocks.claimed(ticket.get())));
  }
}
