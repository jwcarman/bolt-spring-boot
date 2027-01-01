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
import org.junit.jupiter.api.Test;
import org.jwcarman.slack.bolt.annotation.BlockAction;
import org.jwcarman.slack.bolt.annotation.Event;
import org.jwcarman.slack.bolt.annotation.Function;
import org.jwcarman.slack.bolt.annotation.GlobalShortcut;
import org.jwcarman.slack.bolt.annotation.MessageShortcut;
import org.jwcarman.slack.bolt.annotation.SlackController;
import org.jwcarman.slack.bolt.annotation.SlashCommand;
import org.jwcarman.slack.bolt.annotation.ViewSubmission;
import org.jwcarman.slack.bolt.annotation.bind.TeamId;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.annotation.Import;

import com.slack.api.bolt.context.Context;
import com.slack.api.methods.SlackApiException;
import com.slack.api.model.event.AppMentionEvent;

/** An application whose token is that of a whole organization still knows the workspace. */
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@AutoConfigureMockSlack
@SpringBootTest(
    classes = OrganizationWideIT.Application.class,
    webEnvironment = WebEnvironment.RANDOM_PORT,
    properties = {"slack.signing-secret=secret", "slack.bot-token=xoxb-E1"})
class OrganizationWideIT {

  @EnableAutoConfiguration
  @Import(Handlers.class)
  static class Application {}

  @SlackController
  static class Handlers {

    @SlashCommand("/where")
    void command(@TeamId String team, Context context) throws IOException, SlackApiException {
      log(context, team);
    }

    @BlockAction("where")
    void click(@TeamId String team, Context context) throws IOException, SlackApiException {
      log(context, team);
    }

    @GlobalShortcut("where")
    void shortcut(@TeamId String team, Context context) throws IOException, SlackApiException {
      log(context, team);
    }

    @MessageShortcut("where")
    void messageShortcut(@TeamId String team, Context context)
        throws IOException, SlackApiException {
      log(context, team);
    }

    @ViewSubmission("where")
    void modal(@TeamId String team, Context context) throws IOException, SlackApiException {
      log(context, team);
    }

    @Event(AppMentionEvent.class)
    void mention(@TeamId String team, Context context) throws IOException, SlackApiException {
      log(context, team);
    }

    @Function("where")
    void step(@TeamId String team, Context context) throws IOException, SlackApiException {
      log(context, team);
    }

    private static void log(Context context, String team) throws IOException, SlackApiException {
      context.client().chatPostMessage(request -> request.channel("log").text("from " + team));
    }
  }

  @Autowired private SlackSender sender;
  @Autowired private MockSlack slack;

  @Test
  void every_request_has_its_workspace() {
    var workspace = sender.inEnterprise("E1").inTeam("T7");

    workspace.command("/where");
    workspace.clickButton("where", "x");
    workspace.globalShortcut("where");
    workspace.messageShortcut("where", "x");
    workspace.submitView("where", "{}");
    workspace.mention("where?");

    assertThat(slack.calls("chat.postMessage"))
        .hasSize(6)
        .allSatisfy(call -> assertThat(call.parameter("text")).isEqualTo("from T7"));
  }

  @Test
  void a_workflow_step_only_has_its_organization() {
    sender.inEnterprise("E1").inTeam("T7").runFunction("where", "{}");

    assertThat(slack.awaitCall("chat.postMessage").parameter("text")).isEqualTo("from E1");
  }
}
