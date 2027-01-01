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
package org.jwcarman.slack.bolt.test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.UncheckedIOException;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class SlackScopesTest {

  @Test
  void an_event_can_have_several_scopes_or_none() {
    assertThat(SlackScopes.ofEvent("channel_shared"))
        .containsExactly("channels:read", "groups:read");
    assertThat(SlackScopes.ofEvent("app_home_opened")).isEmpty();
  }

  @Test
  void a_method_can_have_other_scopes_for_a_user() {
    assertThat(SlackScopes.ofMethod("bot", "conversations.join")).containsExactly("channels:join");
    assertThat(SlackScopes.ofMethod("user", "conversations.join"))
        .containsExactly("channels:write");
    assertThat(SlackScopes.ofMethod("bot", "views.open")).isEmpty();
  }

  @Test
  void a_missing_list_is_an_error() {
    assertThatThrownBy(() -> SlackScopes.load("missing.properties"))
        .isInstanceOf(UncheckedIOException.class);
  }
}
