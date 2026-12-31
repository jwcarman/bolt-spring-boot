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

import org.jwcarman.slack.bolt.annotation.bind.TriggerId;

import com.slack.api.bolt.request.builtin.AttachmentActionRequest;
import com.slack.api.bolt.request.builtin.BlockActionRequest;
import com.slack.api.bolt.request.builtin.GlobalShortcutRequest;
import com.slack.api.bolt.request.builtin.MessageShortcutRequest;
import com.slack.api.bolt.request.builtin.SlashCommandRequest;
import com.slack.api.bolt.request.builtin.ViewSubmissionRequest;

/** Extracts the trigger ID from the Slack request. */
public final class TriggerIdParameterBinding extends RequestValueBinding {

  /**
   * Creates the binding for the requests of a handler.
   *
   * @param requestType the class of the requests
   * @throws IllegalArgumentException if such a request never has the value
   */
  public TriggerIdParameterBinding(Class<?> requestType) {
    super(
        TriggerId.class,
        requestType,
        from(SlashCommandRequest.class, r -> r.getPayload().getTriggerId()),
        from(BlockActionRequest.class, r -> r.getPayload().getTriggerId()),
        from(ViewSubmissionRequest.class, r -> r.getPayload().getTriggerId()),
        from(GlobalShortcutRequest.class, r -> r.getPayload().getTriggerId()),
        from(MessageShortcutRequest.class, r -> r.getPayload().getTriggerId()),
        from(AttachmentActionRequest.class, r -> r.getPayload().getTriggerId()));
  }
}
