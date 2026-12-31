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
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Stands in for Slack's Web API. It accepts every call the application makes and remembers it. An
 * application in Socket Mode connects to it as well.
 *
 * <p>Bolt asks Slack which workspace a bot token belongs to before it runs a handler. Here, the
 * token {@code xoxb-T2} belongs to the workspace {@code T2}, the token {@code xoxb-E2} to the whole
 * organization {@code E2}, and every other token to {@link SlackSender#DEFAULT_TEAM_ID}.
 */
public final class MockSlack implements AutoCloseable {

  /** The {@link SlackApiCall#method()} of a reply to a request's response URL. */
  public static final String RESPONSE_URL = "response_url";

  private static final String AUTH_TEST = "auth.test";
  private static final String CONNECTIONS_OPEN = "apps.connections.open";
  private static final Set<String> BOLTS_OWN = Set.of(AUTH_TEST, CONNECTIONS_OPEN);
  private static final Pattern WORKSPACE_TOKEN = Pattern.compile("xoxb-(T[A-Z0-9]+)");
  private static final Pattern ORGANIZATION_TOKEN = Pattern.compile("xoxb-(E[A-Z0-9]+)");

  private final List<SlackApiCall> calls = new CopyOnWriteArrayList<>();
  private final Map<String, String> answers = new ConcurrentHashMap<>();
  private final HttpServer server;
  private final MockSocket socket = new MockSocket();

  /**
   * Starts the mock on a free port of this computer.
   *
   * @throws IOException if it cannot listen there
   */
  public MockSlack() throws IOException {
    server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    server.createContext("/", this::answer);
    server.start();
  }

  /**
   * Where the mock listens, for Bolt's {@code methodsEndpointUrlPrefix}.
   *
   * @return the URL, with a slash at its end
   */
  public String url() {
    return "http://localhost:" + server.getAddress().getPort() + "/";
  }

  /**
   * Where the mock accepts connections in Socket Mode. The application gets this address from
   * {@code apps.connections.open}, under the name of the host it called.
   *
   * @return the URL
   */
  public String webSocketUrl() {
    return webSocketUrl("localhost");
  }

  private String webSocketUrl(String host) {
    return "ws://" + host + ":" + socket.port();
  }

  /**
   * The calls the application has made, oldest first. Bolt's own calls to {@code auth.test} and
   * {@code apps.connections.open} are left out.
   *
   * @return the calls since the test began
   */
  public List<SlackApiCall> calls() {
    return calls.stream().filter(call -> !BOLTS_OWN.contains(call.method())).toList();
  }

  /**
   * The calls the application has made to one method, oldest first.
   *
   * @param method the method, such as {@code chat.postMessage}, or {@link #RESPONSE_URL}
   * @return the calls since the test began
   */
  public List<SlackApiCall> calls(String method) {
    return calls.stream().filter(call -> method.equals(call.method())).toList();
  }

  /**
   * Waits up to ten seconds until the application has called a method. A workflow function runs in
   * the background, for example, and calls {@code functions.completeSuccess} at its end.
   *
   * @param method the method, such as {@code functions.completeSuccess}, or {@link #RESPONSE_URL}
   * @return the first call to it since the test began
   * @throws AssertionError if the application does not call it
   */
  public SlackApiCall awaitCall(String method) {
    return awaitCall(method, Duration.ofSeconds(10));
  }

  SlackApiCall awaitCall(String method, Duration timeout) {
    var deadline = System.nanoTime() + timeout.toNanos();
    synchronized (calls) {
      while (calls(method).isEmpty()) {
        var left = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime());
        if (left <= 0) {
          throw new AssertionError(
              "The application did not call %s, only these: %s".formatted(method, calls()));
        }
        try {
          calls.wait(left);
        } catch (InterruptedException e) {
          Thread.currentThread().interrupt();
          throw new AssertionError("Interrupted while waiting for a call to " + method, e);
        }
      }
      return calls(method).getFirst();
    }
  }

  /**
   * Sets what a method answers for the rest of the test. Without this, every method answers {@code
   * {"ok": true}}.
   *
   * @param method the method, such as {@code views.open}
   * @param json the answer, such as {@code {"ok": false, "error": "expired_trigger_id"}}
   */
  public void answer(String method, String json) {
    answers.put(method, json);
  }

  /** Forgets the calls and the answers. This happens by itself before each test. */
  public void reset() {
    calls.clear();
    answers.clear();
  }

  @Override
  public void close() {
    try {
      socket.stop();
      server.stop(0);
    } catch (InterruptedException _) {
      // Stopping the server would clear the interrupt
      server.stop(0);
      Thread.currentThread().interrupt();
    }
  }

  /** Whether an application is connected in Socket Mode. */
  boolean isConnected() {
    return socket.isConnected();
  }

  /** Through Socket Mode if the application has connected that way, otherwise over HTTP. */
  SlackTransport transport(SlackTransport http) {
    return (type, payload) -> {
      // Only known when a request is sent: the application connects after this object is created
      var transport = socket.wasConnected() ? socket : http;
      return transport.send(type, payload);
    };
  }

  String responseUrl() {
    return url() + RESPONSE_URL;
  }

  private void answer(HttpExchange exchange) throws IOException {
    try (exchange) {
      var method = exchange.getRequestURI().getPath().substring(1);
      var token = token(exchange);
      var call = new SlackApiCall(method, token, parameters(exchange));
      synchronized (calls) {
        calls.add(call);
        calls.notifyAll();
      }

      var answer = answers.getOrDefault(method, defaultAnswer(exchange, method, token));
      var body = answer.getBytes(StandardCharsets.UTF_8);
      exchange.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
      exchange.sendResponseHeaders(200, body.length);
      exchange.getResponseBody().write(body);
    }
  }

  private String defaultAnswer(HttpExchange exchange, String method, String token) {
    if (CONNECTIONS_OPEN.equals(method)) {
      var host = exchange.getRequestHeaders().getFirst("Host").replaceFirst(":\\d+$", "");
      return "{\"ok\": true, \"url\": \"%s\"}".formatted(webSocketUrl(host));
    }
    if (!AUTH_TEST.equals(method)) {
      return "{\"ok\": true}";
    }
    var organization = ORGANIZATION_TOKEN.matcher(Objects.toString(token, ""));
    if (organization.matches()) {
      return """
          {"ok": true, "team_id": "%1$s", "enterprise_id": "%1$s", "is_enterprise_install": true,
           "user_id": "UBOT", "bot_id": "BBOT"}"""
          .formatted(organization.group(1));
    }
    var workspace = WORKSPACE_TOKEN.matcher(Objects.toString(token, ""));
    return "{\"ok\": true, \"team_id\": \"%s\", \"user_id\": \"UBOT\", \"bot_id\": \"BBOT\"}"
        .formatted(workspace.matches() ? workspace.group(1) : SlackSender.DEFAULT_TEAM_ID);
  }

  private static String token(HttpExchange exchange) {
    var authorization = exchange.getRequestHeaders().getFirst("Authorization");
    return authorization == null ? null : authorization.replaceFirst("^Bearer ", "");
  }

  private static Map<String, String> parameters(HttpExchange exchange) throws IOException {
    var contentType = Objects.toString(exchange.getRequestHeaders().getFirst("Content-Type"), "");
    var body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    var parameters = new HashMap<String, String>();
    if (contentType.startsWith("application/json")) {
      JsonParser.parseString(body)
          .getAsJsonObject()
          .asMap()
          .forEach((name, value) -> parameters.put(name, text(value)));
    } else if (contentType.startsWith("application/x-www-form-urlencoded") && !body.isEmpty()) {
      for (var parameter : body.split("&")) {
        var parts = parameter.split("=", 2);
        parameters.put(decode(parts[0]), decode(parts[1]));
      }
    }
    return parameters;
  }

  private static String text(JsonElement value) {
    return value.isJsonPrimitive() ? value.getAsString() : value.toString();
  }

  private static String decode(String value) {
    return URLDecoder.decode(value, StandardCharsets.UTF_8);
  }
}
