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
package org.jwcarman.slack.bolt.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.SmartLifecycle;
import org.springframework.core.env.Environment;

/** Requests over HTTP to an application that runs under a context path. */
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@SpringBootTest(
    classes = SlackServletsIT.Application.class,
    webEnvironment = WebEnvironment.RANDOM_PORT,
    properties = {
      "server.servlet.context-path=/tools",
      "slack.signing-secret=secret",
      "slack.client-id=my-client-id",
      "slack.client-secret=client-secret",
      "slack.oauth.scope=commands",
      // Bulla is on the class path for the JDBC store, and does not start without a key
      "bulla.keys.main.alg=LOCAL-HKDF-SHA256",
      "bulla.keys.main.kid=main",
      "bulla.keys.main.secret=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE="
    })
class SlackServletsIT {

  @EnableAutoConfiguration
  static class Application {}

  @Autowired private Environment environment;

  @Test
  void functions_stop_between_the_last_request_and_the_web_server(
      @Autowired SlackFunctions functions,
      @Autowired @Qualifier("webServerGracefulShutdown") SmartLifecycle lastRequest,
      @Autowired @Qualifier("webServerStartStop") SmartLifecycle webServer) {
    assertThat(functions.getPhase())
        .isLessThan(lastRequest.getPhase())
        .isGreaterThan(webServer.getPhase());
  }

  @Test
  void the_install_page_links_to_Slack() throws Exception {
    var response = send(request("/tools/slack/install").GET());

    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(response.body())
        .contains("https://slack.com/oauth/v2/authorize", "client_id=my-client-id");
  }

  @Test
  void the_redirect_URL_is_handled() throws Exception {
    var response = send(request("/tools/slack/oauth_redirect?error=access_denied").GET());

    assertThat(response.body()).contains("access_denied", "/tools/slack/install");
  }

  @Test
  void an_unsigned_event_is_rejected() throws Exception {
    var response =
        send(
            request("/tools/slack/events")
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString("command=/hello&team_id=T1")));

    assertThat(response.statusCode()).isEqualTo(401);
  }

  private HttpRequest.Builder request(String path) {
    var port = environment.getRequiredProperty("local.server.port");
    return HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
  }

  private static HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
    try (var client = HttpClient.newHttpClient()) {
      return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
  }
}
