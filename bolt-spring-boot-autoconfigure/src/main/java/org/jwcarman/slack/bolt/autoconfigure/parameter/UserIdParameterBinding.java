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

import org.jwcarman.slack.bolt.annotation.bind.UserId;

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

/** Extracts the user ID from the Slack request. */
public final class UserIdParameterBinding extends RequestValueBinding {

  /** Creates the binding. */
  public UserIdParameterBinding() {
    super(
        UserId.class,
        from(SlashCommandRequest.class, r -> r.getPayload().getUserId()),
        from(BlockActionRequest.class, r -> r.getPayload().getUser(), part -> part.getId()),
        from(ViewSubmissionRequest.class, r -> r.getPayload().getUser(), part -> part.getId()),
        from(GlobalShortcutRequest.class, r -> r.getPayload().getUser(), part -> part.getId()),
        from(MessageShortcutRequest.class, r -> r.getPayload().getUser(), part -> part.getId()),
        from(DialogSubmissionRequest.class, r -> r.getPayload().getUser(), part -> part.getId()),
        from(DialogSuggestionRequest.class, r -> r.getPayload().getUser(), part -> part.getId()),
        from(DialogCancellationRequest.class, r -> r.getPayload().getUser(), part -> part.getId()),
        from(AttachmentActionRequest.class, r -> r.getPayload().getUser(), part -> part.getId()),
        from(BlockSuggestionRequest.class, r -> r.getPayload().getUser(), part -> part.getId()),
        from(ViewClosedRequest.class, r -> r.getPayload().getUser(), part -> part.getId()),
        fromEvent(EventContext::getRequestUserId));
  }
}
