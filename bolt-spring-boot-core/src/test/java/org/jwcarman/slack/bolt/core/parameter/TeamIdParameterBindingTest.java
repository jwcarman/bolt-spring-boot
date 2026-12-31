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

import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.jwcarman.slack.bolt.core.TestRequests;

import com.slack.api.app_backend.events.payload.AppMentionPayload;
import com.slack.api.app_backend.events.payload.Authorization;
import com.slack.api.bolt.request.Request;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class TeamIdParameterBindingTest {

  /** A handler's binding is created at startup, when the type of its requests is known. */
  private static Object resolve(Object request, Object context) {
    return new TeamIdParameterBinding(request.getClass()).resolve(request, context);
  }

  @Test
  void extracts_from_slash_command() {
    var req = TestRequests.slashCommand("team_id=T12345");
    assertThat(resolve(req, null)).isEqualTo("T12345");
  }

  @Test
  void extracts_from_block_action() {
    var req =
        TestRequests.blockAction(
            """
        {"user":{"id":"U1"},"team":{"id":"T67890"},"actions":[]}""");
    assertThat(resolve(req, null)).isEqualTo("T67890");
  }

  @Test
  void extracts_from_view_submission() {
    var req =
        TestRequests.viewSubmission(
            """
        {"user":{"id":"U1"},"team":{"id":"T11111"},\
        "view":{"state":{"values":{}}}}""");
    assertThat(resolve(req, null)).isEqualTo("T11111");
  }

  @Test
  void extracts_from_global_shortcut() {
    var req =
        TestRequests.globalShortcut(
            """
        {"user":{"id":"U1"},"team":{"id":"T22222"}}""");
    assertThat(resolve(req, null)).isEqualTo("T22222");
  }

  @Test
  void extracts_from_message_shortcut() {
    var req =
        TestRequests.messageShortcut(
            """
        {"user":{"id":"U1"},"team":{"id":"T33333"}}""");
    assertThat(resolve(req, null)).isEqualTo("T33333");
  }

  @Test
  void extracts_from_dialog_submission() {
    var req =
        TestRequests.dialogSubmission(
            """
        {"user":{"id":"U1"},"team":{"id":"T44444"}}""");
    assertThat(resolve(req, null)).isEqualTo("T44444");
  }

  @Test
  void extracts_from_dialog_suggestion() {
    var req =
        TestRequests.dialogSuggestion(
            """
        {"user":{"id":"U1"},"team":{"id":"T55000"}}""");
    assertThat(resolve(req, null)).isEqualTo("T55000");
  }

  @Test
  void extracts_from_dialog_cancellation() {
    var req =
        TestRequests.dialogCancellation(
            """
        {"user":{"id":"U1"},"team":{"id":"T55555"}}""");
    assertThat(resolve(req, null)).isEqualTo("T55555");
  }

  @Test
  void extracts_from_attachment_action() {
    var req =
        TestRequests.attachmentAction(
            """
        {"user":{"id":"U1"},"team":{"id":"T66666"}}""");
    assertThat(resolve(req, null)).isEqualTo("T66666");
  }

  @Test
  void extracts_from_block_suggestion() {
    var req =
        TestRequests.blockSuggestion(
            """
        {"user":{"id":"U1"},"team":{"id":"T77777"}}""");
    assertThat(resolve(req, null)).isEqualTo("T77777");
  }

  @Test
  void extracts_from_view_closed() {
    var req =
        TestRequests.viewClosed(
            """
        {"user":{"id":"U1"},"team":{"id":"T88888"}}""");
    assertThat(resolve(req, null)).isEqualTo("T88888");
  }

  /** What Slack sends when the app is installed for a whole organization. */
  @Nested
  class In_an_organization_wide_installation {

    private static final String REQUEST =
        """
        {"user":{"id":"U1","team_id":"T1"},"team":null,"enterprise":{"id":"E1"},\
        "is_enterprise_install":true,"actions":[],"view":{"state":{"values":{}}}}""";

    static Stream<Request<?>> interactions() {
      return Stream.of(
          TestRequests.blockAction(REQUEST),
          TestRequests.blockSuggestion(REQUEST),
          TestRequests.globalShortcut(REQUEST),
          TestRequests.messageShortcut(REQUEST),
          TestRequests.viewSubmission(REQUEST),
          TestRequests.viewClosed(REQUEST),
          TestRequests.attachmentAction(REQUEST),
          TestRequests.dialogSubmission(REQUEST),
          TestRequests.dialogSuggestion(REQUEST),
          TestRequests.dialogCancellation(REQUEST));
    }

    @ParameterizedTest
    @MethodSource("interactions")
    void an_interaction_has_the_workspace_with_the_user(Request<?> request) {
      assertThat(resolve(request, null)).isEqualTo("T1");
    }

    @Test
    void an_event_has_the_workspace_outside_the_authorization() {
      assertThat(resolve(event("T1", null), null)).isEqualTo("T1");
    }
  }

  @Test
  void the_authorized_workspace_of_an_event_comes_first() {
    assertThat(resolve(event("T-that-shares-the-channel", "T1"), null)).isEqualTo("T1");
  }

  private static AppMentionPayload event(String team, String authorizedTeam) {
    var authorization = new Authorization();
    authorization.setTeamId(authorizedTeam);
    var payload = new AppMentionPayload();
    payload.setTeamId(team);
    payload.setAuthorizations(List.of(authorization));
    return payload;
  }

  @Test
  void throws_for_unsupported_request() {
    assertThatThrownBy(() -> resolve("not a request", null))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
