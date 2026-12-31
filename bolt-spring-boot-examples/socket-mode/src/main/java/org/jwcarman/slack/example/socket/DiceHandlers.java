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
package org.jwcarman.slack.example.socket;

import static com.slack.api.model.block.Blocks.actions;
import static com.slack.api.model.block.Blocks.asBlocks;
import static com.slack.api.model.block.Blocks.section;
import static com.slack.api.model.block.composition.BlockCompositions.markdownText;
import static com.slack.api.model.block.composition.BlockCompositions.plainText;
import static com.slack.api.model.block.element.BlockElements.asElements;
import static com.slack.api.model.block.element.BlockElements.button;

import java.io.IOException;
import java.util.List;
import java.util.random.RandomGenerator;

import org.jwcarman.slack.bolt.annotation.BlockAction;
import org.jwcarman.slack.bolt.annotation.Event;
import org.jwcarman.slack.bolt.annotation.SlackController;
import org.jwcarman.slack.bolt.annotation.SlashCommand;
import org.jwcarman.slack.bolt.annotation.bind.UserId;

import com.slack.api.app_backend.slash_commands.response.SlashCommandResponse;
import com.slack.api.bolt.context.builtin.ActionContext;
import com.slack.api.bolt.context.builtin.EventContext;
import com.slack.api.methods.SlackApiException;
import com.slack.api.model.block.LayoutBlock;
import com.slack.api.model.event.AppMentionEvent;

/** Rolls dice. Handlers look the same as in an app that uses HTTP. */
@SlackController
public class DiceHandlers {

  private final RandomGenerator random = RandomGenerator.getDefault();

  @SlashCommand("/roll")
  public SlashCommandResponse roll(@UserId String userId) {
    return SlashCommandResponse.builder().responseType("in_channel").blocks(rolled(userId)).build();
  }

  @BlockAction("roll-again")
  public void rollAgain(@UserId String userId, ActionContext context) throws IOException {
    context.respond(response -> response.replaceOriginal(true).blocks(rolled(userId)));
  }

  @Event(AppMentionEvent.class)
  public void mention(@UserId String userId, EventContext context)
      throws IOException, SlackApiException {
    context.say("Hi <@%s>! Try `/roll`.".formatted(userId));
  }

  private List<LayoutBlock> rolled(String userId) {
    var text = "<@%s> rolled a *%d* :game_die:".formatted(userId, random.nextInt(1, 7));
    return asBlocks(
        section(section -> section.text(markdownText(text))),
        actions(
            actions ->
                actions.elements(
                    asElements(
                        button(
                            button ->
                                button.actionId("roll-again").text(plainText("Roll again")))))));
  }
}
