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

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.jwcarman.slack.bolt.autoconfigure.SlackAppCustomizer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;

import com.slack.api.app_backend.SlackSignature;
import com.slack.api.bolt.model.builtin.DefaultInstaller;
import com.slack.api.bolt.service.InstallationService;

/** The whole application over HTTP, with a fake in place of Slack. */
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@SpringBootTest(
    webEnvironment = WebEnvironment.RANDOM_PORT,
    properties = {
      "SLACK_SIGNING_SECRET=" + OAuthExampleAppIT.SIGNING_SECRET,
      "SLACK_CLIENT_ID=my-client-id",
      "SLACK_CLIENT_SECRET=my-client-secret",
      "BULLA_LOCAL_KEY=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=",
      "spring.datasource.url=jdbc:h2:mem:slack"
    })
class OAuthExampleAppIT {

  static final String SIGNING_SECRET = "my-signing-secret";

  /** Sends Bolt's calls to the fake instead of Slack. */
  @TestConfiguration
  static class UseFakeSlack {
    @Bean
    FakeSlack fakeSlack() throws IOException {
      return new FakeSlack();
    }

    @Bean
    SlackAppCustomizer callFakeSlack(FakeSlack slack) {
      return app -> app.config().getSlack().getConfig().setMethodsEndpointUrlPrefix(slack.url());
    }
  }

  @LocalServerPort private int port;
  @Autowired private InstallationService installations;
  @Autowired private JdbcTemplate jdbc;

  @Test
  void the_install_page_links_to_Slack() throws Exception {
    var response = send(request("/slack/install").GET());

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
        .doesNotContain("xoxb");
  }

  @Test
  void a_command_is_answered_for_the_workspace_that_sent_it() throws Exception {
    install("T4");
    install("T5");

    assertThat(command("T4").body()).contains("Hello, <@U1>! Your workspace is T4.");
    assertThat(command("T5").body()).contains("Hello, <@U1>! Your workspace is T5.");
  }

  @Test
  void a_command_from_a_workspace_without_the_app_is_not_answered() throws Exception {
    var response = command("T6");

    assertThat(response.statusCode()).isEqualTo(401);
    assertThat(response.body()).doesNotContain("Hello");
  }

  @Test
  void uninstalling_the_app_deletes_the_tokens_of_that_workspace() throws Exception {
    install("T2");
    install("T3");

    // Without a final line break, which Bolt would drop before it checks the signature
    var response =
        send(
            signed(
                "application/json",
                """
                {"type": "event_callback", "team_id": "T2", "api_app_id": "A1",\
                 "event": {"type": "app_uninstalled"}}\
                """));

    assertThat(response.statusCode()).isEqualTo(200);
    // Bolt answers first and deletes in the background
    await()
        .untilAsserted(
            () -> {
              assertThat(installations.findBot(null, "T2")).isNull();
              assertThat(installations.findInstaller(null, "T2", "U1")).isNull();
            });
    assertThat(installations.findBot(null, "T3")).isNotNull();
  }

  private void install(String teamId) throws Exception {
    var installer = new DefaultInstaller();
    installer.setTeamId(teamId);
    installer.setInstallerUserId("U1");
    installer.setBotAccessToken("xoxb-" + teamId);
    installations.saveInstallerAndBot(installer);
  }

  private HttpResponse<String> command(String teamId) throws Exception {
    return send(
        signed(
            "application/x-www-form-urlencoded",
            "command=/hello-oauth&user_id=U1&team_id=" + teamId));
  }

  private HttpRequest.Builder signed(String contentType, String body) {
    var timestamp = String.valueOf(Instant.now().getEpochSecond());
    var signature = new SlackSignature.Generator(SIGNING_SECRET).generate(timestamp, body);
    return request("/slack/events")
        .header("Content-Type", contentType)
        .header(SlackSignature.HeaderNames.X_SLACK_REQUEST_TIMESTAMP, timestamp)
        .header(SlackSignature.HeaderNames.X_SLACK_SIGNATURE, signature)
        .POST(HttpRequest.BodyPublishers.ofString(body));
  }

  private HttpRequest.Builder request(String path) {
    return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
  }

  private static HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
    try (var client = HttpClient.newHttpClient()) {
      return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
  }
}
