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

import org.jwcarman.slack.bolt.annotation.bind.UserName;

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

/** Extracts the user name from the Slack request. */
public final class UserNameParameterBinding extends RequestValueBinding {

  /** Creates the binding. */
  public UserNameParameterBinding() {
    super(
        UserName.class,
        from(SlashCommandRequest.class, r -> r.getPayload().getUserName()),
        from(BlockActionRequest.class, r -> r.getPayload().getUser(), part -> part.getUsername()),
        from(DialogSubmissionRequest.class, r -> r.getPayload().getUser(), part -> part.getName()),
        from(DialogSuggestionRequest.class, r -> r.getPayload().getUser(), part -> part.getName()),
        from(
            DialogCancellationRequest.class, r -> r.getPayload().getUser(), part -> part.getName()),
        from(AttachmentActionRequest.class, r -> r.getPayload().getUser(), part -> part.getName()),
        from(BlockSuggestionRequest.class, r -> r.getPayload().getUser(), part -> part.getName()),
        from(ViewSubmissionRequest.class, r -> r.getPayload().getUser(), part -> part.getName()),
        from(ViewClosedRequest.class, r -> r.getPayload().getUser(), part -> part.getName()),
        from(
            GlobalShortcutRequest.class, r -> r.getPayload().getUser(), part -> part.getUsername()),
        from(MessageShortcutRequest.class, r -> r.getPayload().getUser(), part -> part.getName()));
  }
}
