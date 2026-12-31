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
package org.jwcarman.slack.bolt.core.parameter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.jwcarman.slack.bolt.core.TestRequests;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class ResponseUrlParameterBindingTest {

  /** A handler's binding is created at startup, when the type of its requests is known. */
  private static Object resolve(Object request, Object context) {
    return new ResponseUrlParameterBinding(request.getClass()).resolve(request, context);
  }

  @Test
  void extracts_from_slash_command() {
    var req = TestRequests.slashCommand("response_url=https://hooks.slack.com/1");
    assertThat(resolve(req, null)).isEqualTo("https://hooks.slack.com/1");
  }

  @Test
  void extracts_from_block_action() {
    var req =
        TestRequests.blockAction(
            """
        {"user":{"id":"U1"},"team":{"id":"T1"},\
        "response_url":"https://hooks.slack.com/2","actions":[]}""");
    assertThat(resolve(req, null)).isEqualTo("https://hooks.slack.com/2");
  }

  @Test
  void extracts_from_message_shortcut() {
    var req =
        TestRequests.messageShortcut(
            """
        {"user":{"id":"U1"},"team":{"id":"T1"},\
        "response_url":"https://hooks.slack.com/3"}""");
    assertThat(resolve(req, null)).isEqualTo("https://hooks.slack.com/3");
  }

  @Test
  void extracts_from_dialog_submission() {
    var req =
        TestRequests.dialogSubmission(
            """
        {"user":{"id":"U1"},"team":{"id":"T1"},\
        "response_url":"https://hooks.slack.com/4"}""");
    assertThat(resolve(req, null)).isEqualTo("https://hooks.slack.com/4");
  }

  @Test
  void extracts_from_dialog_cancellation() {
    var req =
        TestRequests.dialogCancellation(
            """
        {"user":{"id":"U1"},"team":{"id":"T1"},\
        "response_url":"https://hooks.slack.com/5"}""");
    assertThat(resolve(req, null)).isEqualTo("https://hooks.slack.com/5");
  }

  @Test
  void extracts_from_attachment_action() {
    var req =
        TestRequests.attachmentAction(
            """
        {"user":{"id":"U1"},"team":{"id":"T1"},\
        "response_url":"https://hooks.slack.com/6"}""");
    assertThat(resolve(req, null)).isEqualTo("https://hooks.slack.com/6");
  }

  @Test
  void throws_for_unsupported_request() {
    assertThatThrownBy(() -> resolve("not a request", null))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
