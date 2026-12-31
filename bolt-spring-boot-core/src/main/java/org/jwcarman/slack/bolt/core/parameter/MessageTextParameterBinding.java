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

import org.jwcarman.slack.bolt.annotation.bind.MessageText;

import com.slack.api.model.event.AppMentionEvent;
import com.slack.api.model.event.MessageEvent;

/** Extracts the message text from an event. */
public final class MessageTextParameterBinding extends RequestValueBinding {

  /**
   * Creates the binding for the events of a handler.
   *
   * @param eventType the class of the events
   * @throws IllegalArgumentException if such an event never has a text
   */
  public MessageTextParameterBinding(Class<?> eventType) {
    super(
        MessageText.class,
        eventType,
        fromEventOf(MessageEvent.class, MessageEvent::getText),
        fromEventOf(AppMentionEvent.class, AppMentionEvent::getText));
  }
}
