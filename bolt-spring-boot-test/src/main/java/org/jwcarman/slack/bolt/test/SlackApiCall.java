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

import java.util.Map;

/**
 * A call the application made to {@link MockSlack}.
 *
 * @param method the method of the Web API, such as {@code chat.postMessage}, or {@link
 *     MockSlack#RESPONSE_URL} for a reply to a request's response URL
 * @param token the token the application called with, or {@code null} if it sent none
 * @param parameters what the application sent. A value that is not plain text, such as {@code
 *     blocks}, is JSON.
 */
public record SlackApiCall(String method, String token, Map<String, String> parameters) {

  /**
   * Creates a call.
   *
   * @param method the method of the Web API
   * @param token the token, or {@code null}
   * @param parameters what the application sent
   */
  public SlackApiCall {
    parameters = Map.copyOf(parameters);
  }

  /**
   * Whether the token belongs to a user. Tests can use any token for a bot. One that expires has a
   * prefix of its own.
   */
  boolean isForUser() {
    return token != null && (token.startsWith("xoxp-") || token.startsWith("xoxe.xoxp-"));
  }

  /**
   * One of the parameters.
   *
   * @param name its name, such as {@code channel}
   * @return its value, or {@code null} if the application did not send it
   */
  public String parameter(String name) {
    return parameters.get(name);
  }
}
