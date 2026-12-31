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

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.slack.api.socket_mode.SocketModeClient;
import com.slack.api.socket_mode.listener.WebSocketMessageListener;

/** Slack's client, with a connection that opens unless a test says otherwise. */
class FakeSocketModeClient {

  final List<String> calls = new CopyOnWriteArrayList<>();
  final List<String> replies = new CopyOnWriteArrayList<>();
  boolean opens = true;
  RuntimeException connectFailure;
  RuntimeException closeFailure;
  private WebSocketMessageListener listener;

  final SocketModeClient client =
      (SocketModeClient)
          Proxy.newProxyInstance(
              getClass().getClassLoader(),
              new Class<?>[] {SocketModeClient.class},
              (proxy, method, arguments) -> answer(method.getName(), arguments));

  private Object answer(String method, Object[] arguments) {
    switch (method) {
      case "verifyConnection" -> {
        return opens;
      }
      case "addWebSocketMessageListener" -> listener = (WebSocketMessageListener) arguments[0];
      case "sendSocketModeResponse" -> replies.add((String) arguments[0]);
      case "connect" -> call(method, connectFailure);
      default -> call(method, closeFailure);
    }
    return null;
  }

  private void call(String method, RuntimeException failure) {
    calls.add(method);
    if (failure != null) {
      throw failure;
    }
  }

  /** Slack sends a slash command. */
  void command(String id, String command) {
    listener.handle(
        """
        {"type": "slash_commands", "envelope_id": "%s",
         "payload": {"command": "%s", "team_id": "T1", "channel_id": "C1", "user_id": "U1"}}
        """
            .formatted(id, command));
  }

  void message(String message) {
    listener.handle(message);
  }
}
