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
import org.jwcarman.slack.bolt.core.TestRequests;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class ActionValueParameterBindingTest {

  /** A handler's binding is created at startup, when the type of its requests is known. */
  private static Object resolve(Object request, Object context) {
    return new ActionValueParameterBinding(request.getClass()).resolve(request, context);
  }

  @Test
  void extracts_from_block_action() {
    var req =
        TestRequests.blockAction(
            """
        {"user":{"id":"U1"},"team":{"id":"T1"},\
        "actions":[{"action_id":"btn","value":"clicked_value"}]}""");
    assertThat(resolve(req, null)).isEqualTo("clicked_value");
  }

  @Test
  void throws_for_unsupported_request() {
    var req = TestRequests.slashCommand("text=hello");
    assertThatThrownBy(() -> resolve(req, null)).isInstanceOf(IllegalArgumentException.class);
  }
}
