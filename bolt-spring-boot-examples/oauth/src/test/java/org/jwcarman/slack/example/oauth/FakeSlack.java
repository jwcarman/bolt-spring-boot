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

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Stands in for Slack's Web API. It accepts every call and remembers it. The token {@code xoxb-T1}
 * belongs to the workspace {@code T1}.
 */
class FakeSlack implements AutoCloseable {

  /** A call to a method of the API, such as {@code chat.postMessage}. */
  record Call(String method, String token, String body) {}

  private final List<Call> calls = new CopyOnWriteArrayList<>();
  private final HttpServer server;

  FakeSlack() throws IOException {
    server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    server.createContext("/", this::answer);
    server.start();
  }

  String url() {
    return "http://localhost:" + server.getAddress().getPort() + "/";
  }

  /** The calls so far, without the one Bolt makes for every request to check the token. */
  List<Call> calls() {
    return calls.stream().filter(call -> !call.method().equals("auth.test")).toList();
  }

  void forgetCalls() {
    calls.clear();
  }

  private void answer(HttpExchange exchange) throws IOException {
    var token = exchange.getRequestHeaders().getFirst("Authorization").replace("Bearer ", "");
    var body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
    calls.add(
        new Call(
            exchange.getRequestURI().getPath().substring(1),
            token,
            URLDecoder.decode(body, StandardCharsets.UTF_8)));
    var answer =
        """
        {"ok": true, "team_id": "%s", "user_id": "UBOT"}"""
            .formatted(token.replace("xoxb-", ""))
            .getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().add("Content-Type", "application/json");
    exchange.sendResponseHeaders(200, answer.length);
    exchange.getResponseBody().write(answer);
    exchange.close();
  }

  @Override
  public void close() {
    server.stop(0);
  }
}
