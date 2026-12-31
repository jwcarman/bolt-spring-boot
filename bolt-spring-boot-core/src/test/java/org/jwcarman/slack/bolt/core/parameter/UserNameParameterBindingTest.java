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
class UserNameParameterBindingTest {

  /** A handler's binding is created at startup, when the type of its requests is known. */
  private static Object resolve(Object request, Object context) {
    return new UserNameParameterBinding(request.getClass()).resolve(request, context);
  }

  @Test
  void extracts_from_slash_command() {
    var req = TestRequests.slashCommand("user_name=jsmith");
    assertThat(resolve(req, null)).isEqualTo("jsmith");
  }

  @Test
  void extracts_from_block_action() {
    // BlockActionPayload.User uses "username" field
    var req =
        TestRequests.blockAction(
            """
        {"user":{"id":"U1","username":"jdoe"},"team":{"id":"T1"},"actions":[]}""");
    assertThat(resolve(req, null)).isEqualTo("jdoe");
  }

  @Test
  void extracts_from_dialog_submission() {
    // DialogSubmissionPayload.User uses "name" field
    var req =
        TestRequests.dialogSubmission(
            """
        {"user":{"id":"U1","name":"alice"},"team":{"id":"T1"}}""");
    assertThat(resolve(req, null)).isEqualTo("alice");
  }

  @Test
  void extracts_from_dialog_suggestion() {
    var req =
        TestRequests.dialogSuggestion(
            """
        {"user":{"id":"U1","name":"bob"},"team":{"id":"T1"}}""");
    assertThat(resolve(req, null)).isEqualTo("bob");
  }

  @Test
  void extracts_from_dialog_cancellation() {
    var req =
        TestRequests.dialogCancellation(
            """
        {"user":{"id":"U1","name":"carol"},"team":{"id":"T1"}}""");
    assertThat(resolve(req, null)).isEqualTo("carol");
  }

  @Test
  void extracts_from_attachment_action() {
    // AttachmentActionPayload.User uses "name" field
    var req =
        TestRequests.attachmentAction(
            """
        {"user":{"id":"U1","name":"dave"},"team":{"id":"T1"}}""");
    assertThat(resolve(req, null)).isEqualTo("dave");
  }

  @Test
  void extracts_from_block_suggestion() {
    // BlockSuggestionPayload.User has both "name" and "username"; binding uses getName()
    var req =
        TestRequests.blockSuggestion(
            """
        {"user":{"id":"U1","name":"eve"},"team":{"id":"T1"}}""");
    assertThat(resolve(req, null)).isEqualTo("eve");
  }

  @Test
  void extracts_from_view_submission() {
    // ViewSubmissionPayload.User uses "name" field
    var req =
        TestRequests.viewSubmission(
            """
        {"user":{"id":"U1","name":"frank"},"team":{"id":"T1"},\
        "view":{"state":{"values":{}}}}""");
    assertThat(resolve(req, null)).isEqualTo("frank");
  }

  @Test
  void extracts_from_view_closed() {
    var req =
        TestRequests.viewClosed(
            """
        {"user":{"id":"U1","name":"grace"},"team":{"id":"T1"}}""");
    assertThat(resolve(req, null)).isEqualTo("grace");
  }

  @Test
  void extracts_from_global_shortcut() {
    // GlobalShortcutPayload.User uses "username" field
    var req =
        TestRequests.globalShortcut(
            """
        {"user":{"id":"U1","username":"heidi"},"team":{"id":"T1"}}""");
    assertThat(resolve(req, null)).isEqualTo("heidi");
  }

  @Test
  void extracts_from_message_shortcut() {
    // MessageShortcutPayload.User uses "name" field
    var req =
        TestRequests.messageShortcut(
            """
        {"user":{"id":"U1","name":"ivan"},"team":{"id":"T1"}}""");
    assertThat(resolve(req, null)).isEqualTo("ivan");
  }

  @Test
  void throws_for_unsupported_request() {
    assertThatThrownBy(() -> resolve("not a request", null))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
