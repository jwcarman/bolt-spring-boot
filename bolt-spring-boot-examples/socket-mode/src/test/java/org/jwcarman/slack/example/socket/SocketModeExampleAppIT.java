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

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.jwcarman.slack.bolt.test.AutoConfigureMockSlack;
import org.jwcarman.slack.bolt.test.MockSlack;
import org.jwcarman.slack.bolt.test.SlackManifest;
import org.jwcarman.slack.bolt.test.SlackSender;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.ApplicationContext;

/** The whole application, connected to a mock in place of Slack. It needs no port of its own. */
@AutoConfigureMockSlack(manifest = "manifest.json")
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@SpringBootTest(
    webEnvironment = WebEnvironment.NONE,
    properties = {"SLACK_APP_TOKEN=xapp-test", "SLACK_BOT_TOKEN=xoxb-test"})
class SocketModeExampleAppIT {

  @Autowired private ApplicationContext context;
  @Autowired private SlackSender sender;
  @Autowired private MockSlack slack;

  @Test
  void the_manifest_matches_the_handlers() {
    assertThat(SlackManifest.read(Path.of("manifest.json")).problems(context)).isEmpty();
  }

  @Test
  void a_command_rolls_for_everyone_to_see() {
    assertThat(sender.command("/roll").body())
        .contains("\"response_type\":\"in_channel\"", "<@U1> rolled a", "roll-again");
  }

  @Test
  void the_button_replaces_the_roll() {
    sender.clickButton("roll-again", "");

    assertThat(slack.calls(MockSlack.RESPONSE_URL))
        .singleElement()
        .satisfies(
            call -> {
              assertThat(call.parameter("replace_original")).isEqualTo("true");
              assertThat(call.parameter("blocks")).contains("<@U1> rolled a");
            });
  }

  @Test
  void a_mention_is_answered() {
    sender.mention("hello");

    assertThat(slack.calls("chat.postMessage"))
        .singleElement()
        .extracting(call -> call.parameter("text"))
        .asString()
        .contains("/roll");
  }
}
