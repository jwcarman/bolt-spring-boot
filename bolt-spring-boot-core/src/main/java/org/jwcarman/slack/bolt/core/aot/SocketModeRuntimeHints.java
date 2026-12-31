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

import java.util.stream.Stream;

import org.springframework.aot.hint.MemberCategory;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.RuntimeHintsRegistrar;
import org.springframework.util.ClassUtils;

/**
 * Lets Bolt open its WebSocket for Socket Mode in a native image. Its client, Tyrus, looks up its
 * own parts and the methods to call by reflection, and ships no reachability metadata. Without
 * Tyrus on the class path, this registers nothing.
 */
final class SocketModeRuntimeHints implements RuntimeHintsRegistrar {

  private static final String CONTAINER =
      "org.glassfish.tyrus.container.grizzly.client.GrizzlyClientContainer";
  private static final String CODERS = "org.glassfish.tyrus.core.coder.";

  @Override
  public void registerHints(RuntimeHints hints, ClassLoader classLoader) {
    if (!ClassUtils.isPresent(CONTAINER, classLoader)) {
      return;
    }
    Stream.of(
            "jakarta.websocket.ClientEndpointConfig$Configurator",
            CONTAINER,
            CODERS + "InputStreamDecoder",
            CODERS + "NoOpByteArrayCoder",
            CODERS + "NoOpByteBufferCoder",
            CODERS + "NoOpTextCoder",
            CODERS + "PrimitiveDecoders$BooleanDecoder",
            CODERS + "PrimitiveDecoders$ByteDecoder",
            CODERS + "PrimitiveDecoders$CharacterDecoder",
            CODERS + "PrimitiveDecoders$DoubleDecoder",
            CODERS + "PrimitiveDecoders$FloatDecoder",
            CODERS + "PrimitiveDecoders$IntegerDecoder",
            CODERS + "PrimitiveDecoders$LongDecoder",
            CODERS + "PrimitiveDecoders$ShortDecoder",
            CODERS + "ReaderDecoder",
            CODERS + "ToStringEncoder")
        .forEach(
            type ->
                register(hints, classLoader, type, MemberCategory.INVOKE_DECLARED_CONSTRUCTORS));
    Stream.of(
            "com.slack.api.jakarta_socket_mode.impl.JakartaSocketModeClientTyrusImpl",
            "jakarta.websocket.Endpoint",
            "org.glassfish.tyrus.core.AnnotatedEndpoint")
        .forEach(
            type -> register(hints, classLoader, type, MemberCategory.INVOKE_DECLARED_METHODS));
    hints.resources().registerPattern("org/glassfish/grizzly/version.properties");
    hints.resources().registerResourceBundle("org.glassfish.grizzly.localization.log");
  }

  private static void register(
      RuntimeHints hints, ClassLoader classLoader, String type, MemberCategory category) {
    hints.reflection().registerTypeIfPresent(classLoader, type, category);
  }
}
