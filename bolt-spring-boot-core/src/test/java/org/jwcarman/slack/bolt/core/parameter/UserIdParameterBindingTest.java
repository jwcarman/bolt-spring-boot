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
class UserIdParameterBindingTest {

  /** A handler's binding is created at startup, when the type of its requests is known. */
  private static Object resolve(Object request, Object context) {
    return new UserIdParameterBinding(request.getClass()).resolve(request, context);
  }

  @Test
  void extracts_from_slash_command() {
    var req = TestRequests.slashCommand("user_id=U12345");
    assertThat(resolve(req, null)).isEqualTo("U12345");
  }

  @Test
  void extracts_from_block_action() {
    var req =
        TestRequests.blockAction(
            """
        {"user":{"id":"U67890"},"team":{"id":"T1"},"actions":[]}""");
    assertThat(resolve(req, null)).isEqualTo("U67890");
  }

  @Test
  void extracts_from_view_submission() {
    var req =
        TestRequests.viewSubmission(
            """
        {"user":{"id":"U11111"},"team":{"id":"T1"},"view":{"state":{"values":{}}}}""");
    assertThat(resolve(req, null)).isEqualTo("U11111");
  }

  @Test
  void extracts_from_global_shortcut() {
    var req =
        TestRequests.globalShortcut(
            """
        {"user":{"id":"U22222"},"team":{"id":"T1"}}""");
    assertThat(resolve(req, null)).isEqualTo("U22222");
  }

  @Test
  void extracts_from_message_shortcut() {
    var req =
        TestRequests.messageShortcut(
            """
        {"user":{"id":"U33333"},"team":{"id":"T1"}}""");
    assertThat(resolve(req, null)).isEqualTo("U33333");
  }

  @Test
  void extracts_from_dialog_submission() {
    var req =
        TestRequests.dialogSubmission(
            """
        {"user":{"id":"U44444"},"team":{"id":"T1"}}""");
    assertThat(resolve(req, null)).isEqualTo("U44444");
  }

  @Test
  void extracts_from_dialog_suggestion() {
    var req =
        TestRequests.dialogSuggestion(
            """
        {"user":{"id":"U55555"},"team":{"id":"T1"}}""");
    assertThat(resolve(req, null)).isEqualTo("U55555");
  }

  @Test
  void extracts_from_dialog_cancellation() {
    var req =
        TestRequests.dialogCancellation(
            """
        {"user":{"id":"U66666"},"team":{"id":"T1"}}""");
    assertThat(resolve(req, null)).isEqualTo("U66666");
  }

  @Test
  void extracts_from_attachment_action() {
    var req =
        TestRequests.attachmentAction(
            """
        {"user":{"id":"U77777"},"team":{"id":"T1"}}""");
    assertThat(resolve(req, null)).isEqualTo("U77777");
  }

  @Test
  void extracts_from_block_suggestion() {
    var req =
        TestRequests.blockSuggestion(
            """
        {"user":{"id":"U88888"},"team":{"id":"T1"}}""");
    assertThat(resolve(req, null)).isEqualTo("U88888");
  }

  @Test
  void extracts_from_view_closed() {
    var req =
        TestRequests.viewClosed(
            """
        {"user":{"id":"U99999"},"team":{"id":"T1"}}""");
    assertThat(resolve(req, null)).isEqualTo("U99999");
  }

  @Test
  void throws_for_unsupported_request() {
    assertThatThrownBy(() -> resolve("not a request", null))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
