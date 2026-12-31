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

/**
 * What the application answered to a request from {@link SlackSender}.
 *
 * @param status the HTTP status: 200 when a handler took the request, 401 when Bolt rejected it and
 *     404 when there is no handler for it
 * @param body the body, which is empty when the handler only acknowledged the request
 */
public record SlackReply(int status, String body) {}
