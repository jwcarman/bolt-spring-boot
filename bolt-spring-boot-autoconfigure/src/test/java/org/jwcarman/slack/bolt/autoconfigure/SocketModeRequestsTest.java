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

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.CyclicBarrier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;

import com.slack.api.bolt.App;
import com.slack.api.bolt.AppConfig;
import com.slack.api.bolt.response.Response;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class SocketModeRequestsTest {

  private final FakeSocketModeClient slack = new FakeSocketModeClient();
  private final App app = new App(AppConfig.builder().build(), List.of());
  private final SocketModeRequests requests = new SocketModeRequests(app, 2);

  SocketModeRequestsTest() {
    slack.client.addWebSocketMessageListener(message -> requests.accept(message, slack.client));
  }

  @AfterEach
  void close() {
    requests.close();
  }

  @Test
  void replies_with_text_as_a_message() {
    app.command("/hello", (request, context) -> Response.ok("hi"));

    slack.command("1", "/hello");
    requests.awaitFinished();

    assertThat(slack.replies)
        .containsExactly("{\"envelope_id\":\"1\",\"payload\":{\"text\":\"hi\"}}");
  }

  @Test
  void replies_with_JSON_as_it_is() {
    app.command("/hello", (request, context) -> Response.json(200, "{\"a\": [1]}"));

    slack.command("1", "/hello");
    requests.awaitFinished();

    assertThat(slack.replies).containsExactly("{\"envelope_id\":\"1\",\"payload\":{\"a\":[1]}}");
  }

  @Test
  void acknowledges_without_a_body() {
    app.command("/hello", (request, context) -> Response.builder().statusCode(200).build());

    slack.command("1", "/hello");
    requests.awaitFinished();

    assertThat(slack.replies).containsExactly("{\"envelope_id\":\"1\"}");
  }

  @Test
  void leaves_a_failed_request_without_a_reply_and_handles_the_next() {
    app.command(
        "/broken",
        (request, context) -> {
          throw new IllegalStateException("broken");
        });
    app.command("/refused", (request, context) -> Response.error(500));
    app.command("/hello", (request, context) -> Response.ok("hi"));

    slack.command("1", "/broken");
    slack.command("2", "/refused");
    slack.command("3", "/hello");
    requests.awaitFinished();

    assertThat(slack.replies).singleElement().asString().contains("\"envelope_id\":\"3\"");
  }

  @Test
  void ignores_what_is_not_a_request() {
    slack.message("{\"type\": \"hello\"}");
    requests.awaitFinished();

    assertThat(slack.replies).isEmpty();
  }

  @Test
  void handles_as_many_requests_at_once_as_it_may() {
    var both = new CyclicBarrier(2);
    app.command(
        "/together",
        (request, context) -> {
          try {
            both.await(5, SECONDS);
          } catch (Exception e) {
            throw new IllegalStateException(e);
          }
          return Response.ok();
        });

    slack.command("1", "/together");
    slack.command("2", "/together");
    requests.awaitFinished();

    assertThat(slack.replies).hasSize(2);
  }
}
