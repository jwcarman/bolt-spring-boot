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

import org.jwcarman.slack.bolt.annotation.bind.ResponseUrl;

import com.slack.api.bolt.request.builtin.AttachmentActionRequest;
import com.slack.api.bolt.request.builtin.BlockActionRequest;
import com.slack.api.bolt.request.builtin.DialogCancellationRequest;
import com.slack.api.bolt.request.builtin.DialogSubmissionRequest;
import com.slack.api.bolt.request.builtin.MessageShortcutRequest;
import com.slack.api.bolt.request.builtin.SlashCommandRequest;

/** Extracts the response URL from the Slack request. */
public final class ResponseUrlParameterBinding extends RequestValueBinding {

  /**
   * Creates the binding for the requests of a handler.
   *
   * @param requestType the class of the requests
   * @throws IllegalArgumentException if such a request never has the value
   */
  public ResponseUrlParameterBinding(Class<?> requestType) {
    super(
        ResponseUrl.class,
        requestType,
        from(SlashCommandRequest.class, r -> r.getPayload().getResponseUrl()),
        from(BlockActionRequest.class, r -> r.getPayload().getResponseUrl()),
        from(MessageShortcutRequest.class, r -> r.getPayload().getResponseUrl()),
        from(DialogSubmissionRequest.class, r -> r.getPayload().getResponseUrl()),
        from(DialogCancellationRequest.class, r -> r.getPayload().getResponseUrl()),
        from(AttachmentActionRequest.class, r -> r.getPayload().getResponseUrl()));
  }
}
