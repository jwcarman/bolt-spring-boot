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

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.jwcarman.slack.bolt.test.AutoConfigureMockSlack;
import org.jwcarman.slack.bolt.test.MockSlack;
import org.jwcarman.slack.bolt.test.SlackManifest;
import org.jwcarman.slack.bolt.test.SlackReply;
import org.jwcarman.slack.bolt.test.SlackSender;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.ApplicationContext;

/** The whole application, connected to a mock in place of Slack. */
@AutoConfigureMockSlack(manifest = "manifest.json")
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@SpringBootTest(
    webEnvironment = WebEnvironment.NONE,
    properties = {"slack.app-token=xapp-test", "slack.bot-token=xoxb-test", "tickets.channel=C42"})
class TicketsExampleAppIT {

  @Autowired private SlackSender sender;
  @Autowired private MockSlack slack;
  @Autowired private ApplicationContext context;
  @Autowired private Tickets tickets;

  @Test
  void the_command_opens_a_form() {
    sender.command("/ticket", "Printer is on fire");

    assertThat(slack.calls("views.open"))
        .singleElement()
        .satisfies(
            call ->
                assertThat(call.parameter("view"))
                    .contains("create-ticket", "Printer is on fire")
                    .contains("\"block_id\":\"title\"", "\"block_id\":\"priority\""));
  }

  @Test
  void a_submitted_form_is_posted_to_the_channel() {
    submit("Printer is on fire");

    assertThat(slack.calls("chat.postMessage"))
        .singleElement()
        .satisfies(
            call -> {
              assertThat(call.parameter("channel")).isEqualTo("C42");
              assertThat(call.parameter("blocks")).contains("Printer is on fire", "URGENT", "@U1");
            });
  }

  @Test
  void a_second_ticket_with_the_same_title_is_sent_back() {
    submit("Coffee machine is empty");

    assertThat(submit("Coffee machine is empty").body())
        .contains("There is already an open ticket with this title");
    assertThat(slack.calls("chat.postMessage")).hasSize(1);
  }

  @Test
  void a_ticket_that_cannot_be_posted_can_be_sent_again() {
    slack.answer(
        "chat.postMessage",
        """
        {"ok": false, "error": "not_in_channel"}""");
    assertThat(submit("Door is stuck").body()).contains("not_in_channel");

    slack.answer(
        "chat.postMessage",
        """
        {"ok": true}""");
    assertThat(submit("Door is stuck").body()).doesNotContain("errors");
  }

  @Test
  void the_first_to_claim_gets_the_ticket() {
    var ticket = tickets.open("Lights are out", Ticket.Priority.URGENT, "U1").orElseThrow();

    sender.asUser("U2", "ann").clickButton("claim", ticket.id());
    sender.asUser("U3", "ben").clickButton("claim", ticket.id());

    assertThat(slack.calls(MockSlack.RESPONSE_URL))
        .hasSize(2)
        .allSatisfy(call -> assertThat(call.parameter("blocks")).contains("Claimed by", "@U2"));
  }

  @Test
  void an_expired_trigger_is_explained() {
    slack.answer(
        "views.open",
        """
        {"ok": false, "error": "expired_trigger_id"}""");

    assertThat(sender.command("/ticket", "Printer is on fire").body())
        .contains("expired_trigger_id");
  }

  @Test
  void the_manifest_matches_the_handlers() {
    assertThat(SlackManifest.read(Path.of("manifest.json")).problems(context)).isEmpty();
  }

  private SlackReply submit(String title) {
    return sender.submitView(
        "create-ticket",
        """
        {"title": {"x1": {"type": "plain_text_input", "value": "%s"}},
         "priority": {"x2": {"type": "static_select", "selected_option": {"value": "URGENT"}}}}"""
            .formatted(title));
  }
}
