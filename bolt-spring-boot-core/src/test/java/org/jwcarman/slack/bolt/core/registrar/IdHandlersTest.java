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
package org.jwcarman.slack.bolt.core.registrar;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.jwcarman.slack.bolt.core.method.MethodBinding;

import com.slack.api.bolt.context.builtin.EventContext;
import com.slack.api.bolt.response.Response;

/** Bolt's own choice among the handlers that match is random, so this makes it. */
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class IdHandlersTest {

  @Test
  void a_pattern_passes_a_request_on_to_the_handler_for_its_exact_id() throws Exception {
    var handlers = new IdHandlers<String, EventContext>("@Test", request -> request);
    handlers.add("approve-all", (request, context) -> Response.ok("exact"));
    handlers.add(
        Pattern.compile("approve-.*"),
        Object.class.getMethod("toString"),
        (request, context) -> Response.ok("pattern"));
    Map<String, MethodBinding<String, EventContext>> registered = new HashMap<>();
    handlers.register((pattern, binding) -> registered.put(pattern.pattern(), binding));

    var ofPattern = registered.get("approve-.*");

    assertThat(ofPattern.invoke("approve-all", null).getBody()).isEqualTo("exact");
    assertThat(ofPattern.invoke("approve-1", null).getBody()).isEqualTo("pattern");
  }
}
