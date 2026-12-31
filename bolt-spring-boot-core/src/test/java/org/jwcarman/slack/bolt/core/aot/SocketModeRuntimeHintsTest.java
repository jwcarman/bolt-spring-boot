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
import static org.springframework.aot.hint.predicate.RuntimeHintsPredicates.resource;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;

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
class SocketModeRuntimeHintsTest {

  private static RuntimeHints hints(ClassLoader classLoader) {
    var hints = new RuntimeHints();
    new SocketModeRuntimeHints().registerHints(hints, classLoader);
    return hints;
  }

  private final RuntimeHints hints = hints(getClass().getClassLoader());

  @ParameterizedTest
  @ValueSource(
      strings = {
        "jakarta.websocket.ClientEndpointConfig$Configurator",
        "org.glassfish.tyrus.container.grizzly.client.GrizzlyClientContainer",
        "org.glassfish.tyrus.core.coder.NoOpTextCoder",
        "org.glassfish.tyrus.core.coder.PrimitiveDecoders$BooleanDecoder"
      })
  void tyrus_can_create_its_parts(String type) {
    assertThat(
            reflection()
                .onType(TypeReference.of(type))
                .withMemberCategory(MemberCategory.INVOKE_DECLARED_CONSTRUCTORS))
        .accepts(hints);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "com.slack.api.jakarta_socket_mode.impl.JakartaSocketModeClientTyrusImpl",
        "jakarta.websocket.Endpoint",
        "org.glassfish.tyrus.core.AnnotatedEndpoint"
      })
  void tyrus_can_call_an_endpoint(String type) {
    assertThat(
            reflection()
                .onType(TypeReference.of(type))
                .withMemberCategory(MemberCategory.INVOKE_DECLARED_METHODS))
        .accepts(hints);
  }

  @Test
  void grizzly_can_read_its_version_and_messages() {
    assertThat(resource().forResource("org/glassfish/grizzly/version.properties")).accepts(hints);
    assertThat(resource().forBundle("org.glassfish.grizzly.localization.log")).accepts(hints);
  }

  @Test
  void there_are_none_without_tyrus() throws IOException {
    try (var empty = new URLClassLoader(new URL[0], null)) {
      var none = hints(empty);

      assertThat(none.reflection().typeHints()).isEmpty();
      assertThat(none.resources().resourceBundleHints()).isEmpty();
    }
  }

  @Test
  void spring_finds_the_registrar() {
    assertThat(AotServices.factories().load(RuntimeHintsRegistrar.class))
        .hasAtLeastOneElementOfType(SocketModeRuntimeHints.class);
  }
}
