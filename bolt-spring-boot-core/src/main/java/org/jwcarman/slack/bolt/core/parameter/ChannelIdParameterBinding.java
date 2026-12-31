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

import org.jwcarman.slack.bolt.annotation.bind.ChannelId;

import com.slack.api.app_backend.dialogs.payload.DialogCancellationPayload;
import com.slack.api.app_backend.dialogs.payload.DialogSubmissionPayload;
import com.slack.api.app_backend.dialogs.payload.DialogSuggestionPayload;
import com.slack.api.app_backend.interactive_components.payload.AttachmentActionPayload;
import com.slack.api.app_backend.interactive_components.payload.BlockActionPayload;
import com.slack.api.app_backend.interactive_components.payload.BlockSuggestionPayload;
import com.slack.api.app_backend.interactive_components.payload.MessageShortcutPayload;
import com.slack.api.bolt.context.builtin.EventContext;
import com.slack.api.bolt.request.builtin.AttachmentActionRequest;
import com.slack.api.bolt.request.builtin.BlockActionRequest;
import com.slack.api.bolt.request.builtin.BlockSuggestionRequest;
import com.slack.api.bolt.request.builtin.DialogCancellationRequest;
import com.slack.api.bolt.request.builtin.DialogSubmissionRequest;
import com.slack.api.bolt.request.builtin.DialogSuggestionRequest;
import com.slack.api.bolt.request.builtin.MessageShortcutRequest;
import com.slack.api.bolt.request.builtin.SlashCommandRequest;

/** Extracts the channel ID from the Slack request. */
public final class ChannelIdParameterBinding extends RequestValueBinding {

  /**
   * Creates the binding for the requests of a handler.
   *
   * @param requestType the class of the requests
   * @throws IllegalArgumentException if such a request never has the value
   */
  public ChannelIdParameterBinding(Class<?> requestType) {
    super(
        ChannelId.class,
        requestType,
        from(SlashCommandRequest.class, r -> r.getPayload().getChannelId()),
        from(
            BlockActionRequest.class,
            r -> r.getPayload().getChannel(),
            BlockActionPayload.Channel::getId),
        from(
            MessageShortcutRequest.class,
            r -> r.getPayload().getChannel(),
            MessageShortcutPayload.Channel::getId),
        from(
            DialogSubmissionRequest.class,
            r -> r.getPayload().getChannel(),
            DialogSubmissionPayload.Channel::getId),
        from(
            DialogSuggestionRequest.class,
            r -> r.getPayload().getChannel(),
            DialogSuggestionPayload.Channel::getId),
        from(
            DialogCancellationRequest.class,
            r -> r.getPayload().getChannel(),
            DialogCancellationPayload.Channel::getId),
        from(
            AttachmentActionRequest.class,
            r -> r.getPayload().getChannel(),
            AttachmentActionPayload.Channel::getId),
        from(
            BlockSuggestionRequest.class,
            r -> r.getPayload().getChannel(),
            BlockSuggestionPayload.Channel::getId),
        fromEvent(EventContext::getChannelId));
  }
}
