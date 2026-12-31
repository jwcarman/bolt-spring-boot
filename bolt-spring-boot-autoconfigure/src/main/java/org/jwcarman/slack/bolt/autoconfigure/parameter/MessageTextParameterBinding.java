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

import org.jwcarman.slack.bolt.annotation.bind.MessageText;

import com.slack.api.app_backend.events.payload.EventsApiPayload;
import com.slack.api.model.event.AppMentionEvent;
import com.slack.api.model.event.Event;
import com.slack.api.model.event.MessageEvent;

/** Extracts the message text from an event payload. */
public final class MessageTextParameterBinding extends RequestValueBinding {

  /** Creates the binding. */
  public MessageTextParameterBinding() {
    super(MessageText.class, from(EventsApiPayload.class, payload -> text(payload.getEvent())));
  }

  /**
   * Whether events of this type have a text to read.
   *
   * @param eventType the event class
   * @return {@code true} for messages and mentions
   */
  public static boolean supportsEvent(Class<?> eventType) {
    return MessageEvent.class.equals(eventType) || AppMentionEvent.class.equals(eventType);
  }

  private static String text(Event event) {
    return switch (event) {
      case MessageEvent message -> message.getText();
      case AppMentionEvent mention -> mention.getText();
      default ->
          throw new IllegalArgumentException(
              "@MessageText not supported for event type " + event.getClass().getSimpleName());
    };
  }
}
