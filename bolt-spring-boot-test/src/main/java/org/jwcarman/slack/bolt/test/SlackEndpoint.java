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

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.stream.Collectors;

import org.springframework.core.env.Environment;

import com.google.gson.JsonObject;
import com.slack.api.app_backend.SlackSignature;
import com.slack.api.bolt.App;

/** Where the application under test receives requests from Slack over HTTP. */
class SlackEndpoint implements SlackTransport {

  private final App app;
  private final String path;
  private final Environment environment;

  SlackEndpoint(App app, String path, Environment environment) {
    this.app = app;
    this.path = path;
    this.environment = environment;
  }

  @Override
  public SlackReply send(RequestType type, JsonObject payload) {
    return switch (type) {
      case COMMAND -> postForm(payload);
      case INTERACTION -> {
        var form = new JsonObject();
        form.addProperty("payload", payload.toString());
        yield postForm(form);
      }
      case EVENT -> post("application/json", payload.toString());
    };
  }

  private SlackReply postForm(JsonObject form) {
    return post(
        "application/x-www-form-urlencoded",
        form.entrySet().stream()
            .map(field -> field.getKey() + "=" + encode(field.getValue().getAsString()))
            .collect(Collectors.joining("&")));
  }

  private static String encode(String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8);
  }

  /** Sends a body, signed with the application's own signing secret. */
  SlackReply post(String contentType, String body) {
    var timestamp = String.valueOf(Instant.now().getEpochSecond());
    var signature =
        new SlackSignature.Generator(app.config().getSigningSecret()).generate(timestamp, body);
    var request =
        HttpRequest.newBuilder(uri())
            .header("Content-Type", contentType)
            .header(SlackSignature.HeaderNames.X_SLACK_REQUEST_TIMESTAMP, timestamp)
            .header(SlackSignature.HeaderNames.X_SLACK_SIGNATURE, signature)
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build();
    try (var client = HttpClient.newHttpClient()) {
      var response = client.send(request, HttpResponse.BodyHandlers.ofString());
      return new SlackReply(response.statusCode(), response.body());
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Interrupted while waiting for the application's reply", e);
    }
  }

  /** The port is only known once the server has started, after this object is created. */
  private URI uri() {
    var port = environment.getProperty("local.server.port");
    if (port == null) {
      throw new IllegalStateException(
          "The test has no running server to send requests to. Use"
              + " @SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT).");
    }
    var contextPath = environment.getProperty("server.servlet.context-path", "");
    return URI.create("http://localhost:" + port + contextPath + path);
  }
}
