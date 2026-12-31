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

import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

import org.jwcarman.slack.bolt.annotation.bind.TeamId;

import com.slack.api.app_backend.dialogs.payload.DialogCancellationPayload;
import com.slack.api.app_backend.dialogs.payload.DialogSubmissionPayload;
import com.slack.api.app_backend.dialogs.payload.DialogSuggestionPayload;
import com.slack.api.app_backend.events.payload.Authorization;
import com.slack.api.app_backend.events.payload.EventsApiPayload;
import com.slack.api.app_backend.interactive_components.payload.AttachmentActionPayload;
import com.slack.api.app_backend.interactive_components.payload.BlockActionPayload;
import com.slack.api.app_backend.interactive_components.payload.BlockSuggestionPayload;
import com.slack.api.app_backend.interactive_components.payload.GlobalShortcutPayload;
import com.slack.api.app_backend.interactive_components.payload.MessageShortcutPayload;
import com.slack.api.app_backend.views.payload.ViewClosedPayload;
import com.slack.api.app_backend.views.payload.ViewSubmissionPayload;
import com.slack.api.bolt.request.builtin.AttachmentActionRequest;
import com.slack.api.bolt.request.builtin.BlockActionRequest;
import com.slack.api.bolt.request.builtin.BlockSuggestionRequest;
import com.slack.api.bolt.request.builtin.DialogCancellationRequest;
import com.slack.api.bolt.request.builtin.DialogSubmissionRequest;
import com.slack.api.bolt.request.builtin.DialogSuggestionRequest;
import com.slack.api.bolt.request.builtin.GlobalShortcutRequest;
import com.slack.api.bolt.request.builtin.MessageShortcutRequest;
import com.slack.api.bolt.request.builtin.SlashCommandRequest;
import com.slack.api.bolt.request.builtin.ViewClosedRequest;
import com.slack.api.bolt.request.builtin.ViewSubmissionRequest;

/**
 * Extracts the team ID from the Slack request. When the app is installed for a whole organization,
 * Slack leaves out the team of an interaction and of an event's authorization. Then it is the team
 * of the user, or the one outside the authorization. Bolt's context is no help there: with a fixed
 * bot token, it has the ID of the organization.
 */
public final class TeamIdParameterBinding extends RequestValueBinding {

  /**
   * Creates the binding for the requests of a handler.
   *
   * @param requestType the class of the requests
   * @throws IllegalArgumentException if such a request never has the value
   */
  public TeamIdParameterBinding(Class<?> requestType) {
    super(
        TeamId.class,
        requestType,
        from(SlashCommandRequest.class, r -> r.getPayload().getTeamId()),
        from(
                BlockActionRequest.class,
                r -> r.getPayload().getTeam(),
                BlockActionPayload.Team::getId)
            .or(
                from(
                    BlockActionRequest.class,
                    r -> r.getPayload().getUser(),
                    BlockActionPayload.User::getTeamId)),
        from(
                ViewSubmissionRequest.class,
                r -> r.getPayload().getTeam(),
                ViewSubmissionPayload.Team::getId)
            .or(
                from(
                    ViewSubmissionRequest.class,
                    r -> r.getPayload().getUser(),
                    ViewSubmissionPayload.User::getTeamId)),
        from(
                GlobalShortcutRequest.class,
                r -> r.getPayload().getTeam(),
                GlobalShortcutPayload.Team::getId)
            .or(
                from(
                    GlobalShortcutRequest.class,
                    r -> r.getPayload().getUser(),
                    GlobalShortcutPayload.User::getTeamId)),
        from(
                MessageShortcutRequest.class,
                r -> r.getPayload().getTeam(),
                MessageShortcutPayload.Team::getId)
            .or(
                from(
                    MessageShortcutRequest.class,
                    r -> r.getPayload().getUser(),
                    MessageShortcutPayload.User::getTeamId)),
        from(
                DialogSubmissionRequest.class,
                r -> r.getPayload().getTeam(),
                DialogSubmissionPayload.Team::getId)
            .or(
                from(
                    DialogSubmissionRequest.class,
                    r -> r.getPayload().getUser(),
                    DialogSubmissionPayload.User::getTeamId)),
        from(
                DialogSuggestionRequest.class,
                r -> r.getPayload().getTeam(),
                DialogSuggestionPayload.Team::getId)
            .or(
                from(
                    DialogSuggestionRequest.class,
                    r -> r.getPayload().getUser(),
                    DialogSuggestionPayload.User::getTeamId)),
        from(
                DialogCancellationRequest.class,
                r -> r.getPayload().getTeam(),
                DialogCancellationPayload.Team::getId)
            .or(
                from(
                    DialogCancellationRequest.class,
                    r -> r.getPayload().getUser(),
                    DialogCancellationPayload.User::getTeamId)),
        from(
                AttachmentActionRequest.class,
                r -> r.getPayload().getTeam(),
                AttachmentActionPayload.Team::getId)
            .or(
                from(
                    AttachmentActionRequest.class,
                    r -> r.getPayload().getUser(),
                    AttachmentActionPayload.User::getTeamId)),
        from(
                BlockSuggestionRequest.class,
                r -> r.getPayload().getTeam(),
                BlockSuggestionPayload.Team::getId)
            .or(
                from(
                    BlockSuggestionRequest.class,
                    r -> r.getPayload().getUser(),
                    BlockSuggestionPayload.User::getTeamId)),
        from(ViewClosedRequest.class, r -> r.getPayload().getTeam(), ViewClosedPayload.Team::getId)
            .or(
                from(
                    ViewClosedRequest.class,
                    r -> r.getPayload().getUser(),
                    ViewClosedPayload.User::getTeamId)),
        fromEventPayload(TeamIdParameterBinding::authorizedTeam)
            .or(fromEventPayload(EventsApiPayload::getTeamId)));
  }

  /** The app's own team, which in a shared channel is not always the one the event comes from. */
  private static String authorizedTeam(EventsApiPayload<?> payload) {
    return Stream.ofNullable(payload.getAuthorizations())
        .flatMap(List::stream)
        .map(Authorization::getTeamId)
        .filter(Objects::nonNull)
        .findFirst()
        .orElse(null);
  }
}
