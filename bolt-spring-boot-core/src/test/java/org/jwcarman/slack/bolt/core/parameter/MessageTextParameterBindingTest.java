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

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;

import com.slack.api.app_backend.events.payload.AppMentionPayload;
import com.slack.api.app_backend.events.payload.EventsApiPayload;
import com.slack.api.app_backend.events.payload.FileDeletedPayload;
import com.slack.api.app_backend.events.payload.MessagePayload;
import com.slack.api.bolt.request.builtin.SlashCommandRequest;
import com.slack.api.model.event.AppMentionEvent;
import com.slack.api.model.event.FileDeletedEvent;
import com.slack.api.model.event.MessageEvent;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class MessageTextParameterBindingTest {

  /** A handler's binding is created at startup, when the type of its requests is known. */
  private static Object resolve(EventsApiPayload<?> request, Object context) {
    return new MessageTextParameterBinding(request.getEvent().getClass()).resolve(request, context);
  }

  @Test
  void extracts_from_message_event() {
    MessageEvent event = new MessageEvent();
    event.setText("hello from message");
    MessagePayload payload = new MessagePayload();
    payload.setEvent(event);
    assertThat(resolve(payload, null)).isEqualTo("hello from message");
  }

  @Test
  void extracts_from_app_mention_event() {
    AppMentionEvent event = new AppMentionEvent();
    event.setText("hey bot");
    AppMentionPayload payload = new AppMentionPayload();
    payload.setEvent(event);
    assertThat(resolve(payload, null)).isEqualTo("hey bot");
  }

  @Test
  void throws_for_unsupported_event_type() {
    FileDeletedEvent event = new FileDeletedEvent();
    FileDeletedPayload payload = new FileDeletedPayload();
    payload.setEvent(event);
    assertThatThrownBy(() -> resolve(payload, null)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void throws_for_unsupported_request() {
    assertThatThrownBy(() -> new MessageTextParameterBinding(SlashCommandRequest.class))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
