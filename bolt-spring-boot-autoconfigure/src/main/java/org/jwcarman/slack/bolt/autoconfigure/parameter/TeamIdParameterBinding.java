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
package org.jwcarman.slack.bolt.autoconfigure.parameter;

import org.jwcarman.slack.bolt.annotation.bind.TeamId;

import com.slack.api.app_backend.dialogs.payload.DialogCancellationPayload;
import com.slack.api.app_backend.dialogs.payload.DialogSubmissionPayload;
import com.slack.api.app_backend.dialogs.payload.DialogSuggestionPayload;
import com.slack.api.app_backend.interactive_components.payload.AttachmentActionPayload;
import com.slack.api.app_backend.interactive_components.payload.BlockActionPayload;
import com.slack.api.app_backend.interactive_components.payload.BlockSuggestionPayload;
import com.slack.api.app_backend.interactive_components.payload.GlobalShortcutPayload;
import com.slack.api.app_backend.interactive_components.payload.MessageShortcutPayload;
import com.slack.api.app_backend.views.payload.ViewClosedPayload;
import com.slack.api.app_backend.views.payload.ViewSubmissionPayload;
import com.slack.api.bolt.context.builtin.EventContext;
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

/** Extracts the team ID from the Slack request. */
public final class TeamIdParameterBinding extends RequestValueBinding {

  /** Creates the binding. */
  public TeamIdParameterBinding() {
    super(
        TeamId.class,
        from(SlashCommandRequest.class, r -> r.getPayload().getTeamId()),
        from(
            BlockActionRequest.class,
            r -> r.getPayload().getTeam(),
            BlockActionPayload.Team::getId),
        from(
            ViewSubmissionRequest.class,
            r -> r.getPayload().getTeam(),
            ViewSubmissionPayload.Team::getId),
        from(
            GlobalShortcutRequest.class,
            r -> r.getPayload().getTeam(),
            GlobalShortcutPayload.Team::getId),
        from(
            MessageShortcutRequest.class,
            r -> r.getPayload().getTeam(),
            MessageShortcutPayload.Team::getId),
        from(
            DialogSubmissionRequest.class,
            r -> r.getPayload().getTeam(),
            DialogSubmissionPayload.Team::getId),
        from(
            DialogSuggestionRequest.class,
            r -> r.getPayload().getTeam(),
            DialogSuggestionPayload.Team::getId),
        from(
            DialogCancellationRequest.class,
            r -> r.getPayload().getTeam(),
            DialogCancellationPayload.Team::getId),
        from(
            AttachmentActionRequest.class,
            r -> r.getPayload().getTeam(),
            AttachmentActionPayload.Team::getId),
        from(
            BlockSuggestionRequest.class,
            r -> r.getPayload().getTeam(),
            BlockSuggestionPayload.Team::getId),
        from(ViewClosedRequest.class, r -> r.getPayload().getTeam(), ViewClosedPayload.Team::getId),
        fromEvent(EventContext::getTeamId));
  }
}
