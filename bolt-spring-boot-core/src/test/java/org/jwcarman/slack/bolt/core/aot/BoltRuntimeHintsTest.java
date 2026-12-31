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
package org.jwcarman.slack.bolt.core.aot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.aot.hint.predicate.RuntimeHintsPredicates.reflection;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.aot.hint.MemberCategory;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.RuntimeHintsRegistrar;
import org.springframework.aot.hint.TypeReference;
import org.springframework.beans.factory.aot.AotServices;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class BoltRuntimeHintsTest {

  private final RuntimeHints hints = new RuntimeHints();

  @BeforeEach
  void register_the_hints() {
    new BoltRuntimeHints().registerHints(hints, getClass().getClassLoader());
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "com.slack.api.model.event.AppMentionEvent",
        "com.slack.api.model.event.AppMentionEvent$Edited",
        "com.slack.api.model.block.RichTextBlock",
        "com.slack.api.model.view.ViewState$Value",
        "com.slack.api.methods.response.chat.ChatPostMessageResponse",
        "com.slack.api.app_backend.interactive_components.payload.BlockActionPayload$Action",
        "com.slack.api.app_backend.slash_commands.response.SlashCommandResponse",
        "com.slack.api.bolt.model.builtin.DefaultInstaller",
        "com.slack.api.bolt.util.EventsApiPayloadParser$BoltEventPayload",
        "com.slack.api.bolt.jakarta_socket_mode.request.SocketModeRequestParser$GenericSocketModeEnvelope"
      })
  void gson_can_read_and_write_a_type_of_bolt(String type) {
    assertThat(
            reflection()
                .onType(TypeReference.of(type))
                .withMemberCategories(
                    MemberCategory.ACCESS_DECLARED_FIELDS,
                    MemberCategory.INVOKE_DECLARED_CONSTRUCTORS,
                    MemberCategory.UNSAFE_ALLOCATED))
        .accepts(hints);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "com.slack.api.model.event.Event",
        "com.slack.api.model.view.View$ViewBuilder",
        "com.slack.api.bolt.App"
      })
  void a_type_that_is_no_json_stays_out_of_the_image(String type) {
    assertThat(reflection().onType(TypeReference.of(type)).negate()).accepts(hints);
  }

  @Test
  void the_types_come_from_the_class_loader_of_the_application() throws IOException {
    var withoutBolt = new RuntimeHints();
    try (var empty = new URLClassLoader(new URL[0], null)) {
      new BoltRuntimeHints().registerHints(withoutBolt, empty);
    }

    assertThat(withoutBolt.reflection().typeHints()).isEmpty();
  }

  @Test
  void spring_finds_the_hints() {
    assertThat(AotServices.factories().load(RuntimeHintsRegistrar.class))
        .hasAtLeastOneElementOfType(BoltRuntimeHints.class);
  }
}
