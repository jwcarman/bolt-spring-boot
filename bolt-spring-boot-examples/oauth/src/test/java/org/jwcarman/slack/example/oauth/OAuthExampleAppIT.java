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
package org.jwcarman.slack.example.oauth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.jwcarman.slack.bolt.annotation.Function;
import org.jwcarman.slack.bolt.annotation.SlackController;
import org.jwcarman.slack.bolt.test.AutoConfigureMockSlack;
import org.jwcarman.slack.bolt.test.MockSlack;
import org.jwcarman.slack.bolt.test.SlackSender;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import com.slack.api.bolt.model.builtin.DefaultInstaller;
import com.slack.api.bolt.service.InstallationService;

/** The whole application over HTTP, with a mock in place of Slack. */
@AutoConfigureMockSlack
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@SpringBootTest(
    webEnvironment = WebEnvironment.RANDOM_PORT,
    properties = {
      "SLACK_SIGNING_SECRET=my-signing-secret",
      "SLACK_CLIENT_ID=my-client-id",
      "SLACK_CLIENT_SECRET=my-client-secret",
      "BULLA_LOCAL_KEY=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=",
      "spring.datasource.url=jdbc:h2:mem:slack"
    })
@Import(OAuthExampleAppIT.Steps.class)
class OAuthExampleAppIT {

  /** The example has no workflow steps, but an application with OAuth can. */
  @SlackController
  @TestComponent
  static class Steps {
    @Function("count")
    Map<String, Object> count(String text) {
      return Map.of("length", text.length());
    }
  }

  @LocalServerPort private int port;
  @Autowired private SlackSender sender;
  @Autowired private MockSlack slack;
  @Autowired private InstallationService installations;
  @Autowired private JdbcTemplate jdbc;

  @Test
  void the_install_page_links_to_Slack() throws Exception {
    HttpResponse<String> response;
    try (var client = HttpClient.newHttpClient()) {
      response =
          client.send(
              HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/slack/install"))
                  .build(),
              HttpResponse.BodyHandlers.ofString());
    }

    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(response.body())
        .contains(
            "https://slack.com/oauth/v2/authorize", "client_id=my-client-id", "scope=commands");
  }

  @Test
  void an_installation_is_encrypted_in_the_database() throws Exception {
    install("T1");

    assertThat(installations.findBot(null, "T1").getBotAccessToken()).isEqualTo("xoxb-T1");
    assertThat(jdbc.queryForList("SELECT data FROM slack_bot WHERE team_id = 'T1'", String.class))
        .singleElement()
        .asString()
        .doesNotContain("xoxb-T1");
  }

  @Test
  void a_command_is_answered_for_the_workspace_that_sent_it() throws Exception {
    install("T4");
    install("T5");

    assertThat(sender.inTeam("T4").command("/hello-oauth").body())
        .contains("Hello, <@U1>! Your workspace is T4.");
    assertThat(sender.inTeam("T5").command("/hello-oauth").body())
        .contains("Hello, <@U1>! Your workspace is T5.");
  }

  @Test
  void a_command_from_a_workspace_without_the_app_asks_the_user_to_install_it() {
    var reply = sender.inTeam("T6").command("/hello-oauth");

    assertThat(reply.body()).isEmpty();
    assertThat(slack.calls(MockSlack.RESPONSE_URL))
        .singleElement()
        .extracting(call -> call.parameter("text"))
        .asString()
        .contains("install");
  }

  @Test
  void uninstalling_the_app_deletes_the_tokens_of_that_workspace() throws Exception {
    install("T2");
    install("T3");

    var reply = sender.inTeam("T2").event("{\"type\": \"app_uninstalled\"}");

    assertThat(reply.status()).isEqualTo(200);
    // Bolt answers first and deletes in the background
    await()
        .untilAsserted(
            () -> {
              assertThat(installations.findBot(null, "T2")).isNull();
              assertThat(installations.findInstaller(null, "T2", "U1")).isNull();
            });
    assertThat(installations.findBot(null, "T3")).isNotNull();
  }

  @Test
  void an_organization_wide_installation_serves_its_workspaces_until_it_is_removed()
      throws Exception {
    installForOrganization("E1");
    var workspace = sender.inEnterprise("E1").inTeam("T7");

    assertThat(workspace.command("/hello-oauth").body())
        .contains("Hello, <@U1>! Your workspace is T7.");

    workspace.event("{\"type\": \"app_uninstalled\"}");
    await().untilAsserted(() -> assertThat(installations.findBot("E1", "T7")).isNull());
  }

  @Test
  void a_workflow_step_finds_the_organization_wide_installation() throws Exception {
    installForOrganization("E2");

    var reply = sender.inEnterprise("E2").runFunction("count", "{\"text\": \"abc\"}", "length");

    assertThat(reply.status()).isEqualTo(200);
    assertThat(slack.awaitCall("functions.completeSuccess").parameter("outputs"))
        .isEqualTo("{\"length\":3}");
  }

  private void installForOrganization(String enterpriseId) throws Exception {
    var installer = new DefaultInstaller();
    installer.setEnterpriseId(enterpriseId);
    installer.setIsEnterpriseInstall(true);
    installer.setInstallerUserId("U1");
    installer.setBotAccessToken("xoxb-" + enterpriseId);
    installations.saveInstallerAndBot(installer);
  }

  private void install(String teamId) throws Exception {
    var installer = new DefaultInstaller();
    installer.setTeamId(teamId);
    installer.setInstallerUserId("U1");
    installer.setBotAccessToken("xoxb-" + teamId);
    installations.saveInstallerAndBot(installer);
  }
}
