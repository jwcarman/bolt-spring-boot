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

import static com.slack.api.model.block.Blocks.actions;
import static com.slack.api.model.block.Blocks.asBlocks;
import static com.slack.api.model.block.Blocks.input;
import static com.slack.api.model.block.Blocks.section;
import static com.slack.api.model.block.composition.BlockCompositions.markdownText;
import static com.slack.api.model.block.composition.BlockCompositions.option;
import static com.slack.api.model.block.composition.BlockCompositions.plainText;
import static com.slack.api.model.block.element.BlockElements.asElements;
import static com.slack.api.model.block.element.BlockElements.button;
import static com.slack.api.model.block.element.BlockElements.plainTextInput;
import static com.slack.api.model.block.element.BlockElements.staticSelect;
import static com.slack.api.model.view.Views.view;
import static com.slack.api.model.view.Views.viewSubmit;
import static com.slack.api.model.view.Views.viewTitle;

import java.util.List;
import java.util.stream.Stream;

import com.slack.api.model.block.LayoutBlock;
import com.slack.api.model.view.View;

/** What the app shows in Slack. */
final class TicketBlocks {

  private TicketBlocks() {}

  static View form(String title) {
    var priorities =
        Stream.of(Ticket.Priority.values())
            .map(priority -> option(plainText(priority.name()), priority.name()))
            .toList();
    return view(
        v ->
            v.type("modal")
                .callbackId("create-ticket")
                .title(viewTitle(t -> t.type("plain_text").text("New ticket")))
                .submit(viewSubmit(s -> s.type("plain_text").text("Create")))
                .blocks(
                    asBlocks(
                        input(
                            i ->
                                i.blockId("title")
                                    .label(plainText("Title"))
                                    .element(plainTextInput(t -> t.initialValue(title)))),
                        input(
                            i ->
                                i.blockId("priority")
                                    .label(plainText("Priority"))
                                    .element(staticSelect(s -> s.options(priorities)))))));
  }

  static List<LayoutBlock> open(Ticket ticket) {
    return asBlocks(
        title(ticket),
        section(s -> s.text(markdownText(details(ticket)))),
        actions(
            a ->
                a.elements(
                    asElements(
                        button(
                            b ->
                                b.actionId("claim")
                                    .value(ticket.id())
                                    .text(plainText("Claim")))))));
  }

  static List<LayoutBlock> claimed(Ticket ticket) {
    return asBlocks(
        title(ticket),
        section(
            s ->
                s.text(
                    markdownText(details(ticket) + "\nClaimed by <@" + ticket.claimedBy() + ">"))));
  }

  /** Plain text, so that a title such as "<!channel>" doesn't notify the whole channel. */
  private static LayoutBlock title(Ticket ticket) {
    return section(s -> s.text(plainText(ticket.title())));
  }

  private static String details(Ticket ticket) {
    return "%s, opened by <@%s>".formatted(ticket.priority(), ticket.openedBy());
  }
}
