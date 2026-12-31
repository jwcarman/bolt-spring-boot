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

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.jwcarman.slack.bolt.annotation.bind.Block;
import org.jwcarman.slack.bolt.core.TestRequests;
import org.springframework.core.convert.support.DefaultConversionService;

import com.slack.api.bolt.context.builtin.ViewSubmissionContext;
import com.slack.api.bolt.request.builtin.ViewSubmissionRequest;

/** A {@code @Block} parameter that is not a record gets the value of the block's only input. */
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class BlockValueParameterBindingTest {

  enum Priority {
    HIGH
  }

  static class NotConvertible {}

  /** Only the signatures matter. */
  interface Handlers {
    void text(@Block("title") String title);

    void number(@Block("title") int count);

    void choice(@Block("title") Priority priority);

    void choices(@Block("title") Set<Priority> priorities);

    void day(@Block("title") LocalDate day);

    void impossible(@Block("title") NotConvertible value);
  }

  @Test
  void a_text() {
    assertThat(bind("text", input("plain_text_input", "\"value\": \"Printer\"")))
        .isEqualTo("Printer");
  }

  @Test
  void a_number() {
    assertThat(bind("number", input("number_input", "\"value\": \"7\""))).isEqualTo(7);
  }

  @Test
  void a_number_left_empty_is_zero() {
    assertThat(bind("number", input("number_input", "\"value\": null"))).isEqualTo(0);
  }

  @Test
  void a_choice() {
    assertThat(bind("choice", input("static_select", "\"selected_option\": {\"value\": \"HIGH\"}")))
        .isEqualTo(Priority.HIGH);
  }

  @Test
  void several_choices() {
    assertThat(
            bind("choices", input("checkboxes", "\"selected_options\": [{\"value\": \"HIGH\"}]")))
        .isEqualTo(Set.of(Priority.HIGH));
  }

  @Test
  void a_day() {
    assertThat(bind("day", input("datepicker", "\"selected_date\": \"2026-12-31\"")))
        .isEqualTo(LocalDate.of(2026, 12, 31));
  }

  @Test
  void several_inputs_need_a_record() {
    var values =
        """
        {"title": {"from": {"type": "timepicker", "selected_time": "08:00"},
                   "to": {"type": "timepicker", "selected_time": "17:00"}}}""";

    assertThatThrownBy(() -> bind("text", values))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("has several inputs, so its @Block parameter must be a record");
  }

  @Test
  void a_missing_block_is_an_error() {
    assertThatThrownBy(() -> bind("text", "{}"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("Block 'title' not found");
  }

  @Test
  void a_type_that_nothing_converts_to_is_rejected_at_startup() {
    assertThatThrownBy(() -> bindings("impossible"))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("NotConvertible is neither");
  }

  private static String input(String type, String value) {
    return "{\"title\": {\"x\": {\"type\": \"%s\", %s}}}".formatted(type, value);
  }

  private static List<ParameterBinding> bindings(String handler) {
    var method =
        Arrays.stream(Handlers.class.getDeclaredMethods())
            .filter(candidate -> candidate.getName().equals(handler))
            .findFirst()
            .orElseThrow();
    return List.of(
        new ParameterBindingFactory(new DefaultConversionService())
            .createBindings(method, ViewSubmissionRequest.class, ViewSubmissionContext.class));
  }

  private static Object bind(String handler, String values) {
    return bindings(handler)
        .getFirst()
        .resolve(
            TestRequests.viewSubmission(
                "{\"user\": {\"id\": \"U1\"}, \"view\": {\"state\": {\"values\": %s}}}"
                    .formatted(values)),
            null);
  }
}
