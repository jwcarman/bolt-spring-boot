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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.jwcarman.slack.bolt.autoconfigure.TestRequests;
import org.springframework.core.convert.ConversionService;
import org.springframework.core.convert.support.DefaultConversionService;

/** What each kind of modal input becomes in a {@code @Block} record. */
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class BlockInputsTest {

  private static final ConversionService CONVERSIONS = new DefaultConversionService();

  record Text(String field) {}

  record Texts(List<String> field) {}

  record Number(Integer field) {}

  record PrimitiveNumber(int field) {}

  record Numbers(List<Integer> field) {}

  enum Priority {
    LOW,
    HIGH
  }

  record Priorities(Set<Priority> field) {}

  record Day(LocalDate field) {}

  record Time(LocalTime field) {}

  record Moment(Instant field) {}

  record Seconds(long field) {}

  record Maybe(Optional<String> field) {}

  private record Hidden(String field) {}

  static class NotARecord {}

  @Nested
  class An_input_left_empty {

    @Test
    void is_null_for_a_time_picker() {
      assertThat(bind(Time.class, "{\"type\":\"timepicker\",\"selected_time\":null}"))
          .isEqualTo(new Time(null));
    }

    @Test
    void is_null_for_a_select() {
      assertThat(bind(Text.class, "{\"type\":\"static_select\",\"selected_option\":null}"))
          .isEqualTo(new Text(null));
    }

    @Test
    void is_null_for_radio_buttons() {
      assertThat(bind(Text.class, "{\"type\":\"radio_buttons\",\"selected_option\":null}"))
          .isEqualTo(new Text(null));
    }

    @Test
    void is_an_empty_list_for_a_multi_select() {
      assertThat(bind(Texts.class, "{\"type\":\"multi_static_select\",\"selected_options\":[]}"))
          .isEqualTo(new Texts(List.of()));
    }

    @Test
    void is_an_empty_list_when_Slack_sends_no_options() {
      assertThat(bind(Texts.class, "{\"type\":\"checkboxes\"}")).isEqualTo(new Texts(List.of()));
    }

    @Test
    void is_null_for_a_number() {
      assertThat(bind(Number.class, "{\"type\":\"number_input\",\"value\":null}"))
          .isEqualTo(new Number(null));
    }

    @Test
    void is_zero_for_a_primitive_number() {
      assertThat(bind(PrimitiveNumber.class, "{\"type\":\"number_input\",\"value\":null}"))
          .isEqualTo(new PrimitiveNumber(0));
    }

    @Test
    void is_zero_for_a_primitive_number_typed_as_text() {
      assertThat(bind(PrimitiveNumber.class, "{\"type\":\"plain_text_input\",\"value\":\"\"}"))
          .isEqualTo(new PrimitiveNumber(0));
    }

    @Test
    void is_an_empty_optional() {
      assertThat(bind(Maybe.class, "{\"type\":\"plain_text_input\",\"value\":null}"))
          .isEqualTo(new Maybe(Optional.empty()));
    }

    @Test
    void is_null_for_a_date() {
      assertThat(bind(Day.class, "{\"type\":\"datepicker\",\"selected_date\":null}"))
          .isEqualTo(new Day(null));
    }

    @Test
    void is_null_for_a_date_and_time() {
      assertThat(bind(Moment.class, "{\"type\":\"datetimepicker\"}")).isEqualTo(new Moment(null));
    }
  }

  @Nested
  class A_choice {

    @Test
    void is_the_value_of_a_radio_button() {
      assertThat(
              bind(
                  Text.class, "{\"type\":\"radio_buttons\",\"selected_option\":{\"value\":\"a\"}}"))
          .isEqualTo(new Text("a"));
    }

    @Test
    void is_the_values_of_checkboxes() {
      assertThat(
              bind(
                  Texts.class,
                  "{\"type\":\"checkboxes\",\"selected_options\":[{\"value\":\"a\"},{\"value\":\"b\"}]}"))
          .isEqualTo(new Texts(List.of("a", "b")));
    }

    @Test
    void converts_each_element_of_a_list() {
      assertThat(
              bind(
                  Numbers.class,
                  "{\"type\":\"multi_static_select\",\"selected_options\":[{\"value\":\"1\"},{\"value\":\"2\"}]}"))
          .isEqualTo(new Numbers(List.of(1, 2)));
    }

    @Test
    void converts_to_a_set_of_enum_constants() {
      assertThat(
              bind(
                  Priorities.class,
                  "{\"type\":\"checkboxes\",\"selected_options\":[{\"value\":\"HIGH\"}]}"))
          .isEqualTo(new Priorities(Set.of(Priority.HIGH)));
    }
  }

  @Nested
  class A_date_or_time {

    @Test
    void is_a_local_date_from_a_date_picker() {
      assertThat(bind(Day.class, "{\"type\":\"datepicker\",\"selected_date\":\"2026-04-03\"}"))
          .isEqualTo(new Day(LocalDate.of(2026, 4, 3)));
    }

    @Test
    void is_a_local_time_from_a_time_picker() {
      assertThat(bind(Time.class, "{\"type\":\"timepicker\",\"selected_time\":\"09:30\"}"))
          .isEqualTo(new Time(LocalTime.of(9, 30)));
    }

    @Test
    void is_text_from_a_time_picker_when_text_is_wanted() {
      assertThat(bind(Text.class, "{\"type\":\"timepicker\",\"selected_time\":\"09:30\"}"))
          .isEqualTo(new Text("09:30"));
    }

    @Test
    void is_an_instant_from_a_date_time_picker() {
      assertThat(
              bind(Moment.class, "{\"type\":\"datetimepicker\",\"selected_date_time\":1775208600}"))
          .isEqualTo(new Moment(Instant.ofEpochSecond(1775208600)));
    }

    @Test
    void is_epoch_seconds_when_a_number_is_wanted() {
      assertThat(
              bind(
                  Seconds.class, "{\"type\":\"datetimepicker\",\"selected_date_time\":1775208600}"))
          .isEqualTo(new Seconds(1775208600));
    }
  }

  @Nested
  class The_type_of_the_parameter {

    @Test
    void can_be_a_private_record() {
      assertThat(bind(Hidden.class, "{\"type\":\"plain_text_input\",\"value\":\"hi\"}"))
          .isEqualTo(new Hidden("hi"));
    }

    @Test
    void has_to_be_a_record() {
      assertThatThrownBy(() -> new BlockParameterBinding("block", NotARecord.class, CONVERSIONS))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("NotARecord")
          .hasMessageContaining("record");
    }
  }

  private static Object bind(Class<?> type, String input) {
    var request =
        TestRequests.viewSubmission(
            "{\"user\":{\"id\":\"U1\"},\"view\":{\"state\":{\"values\":{\"block\":{\"field\":"
                + input
                + "}}}}}");
    return new BlockParameterBinding("block", type, CONVERSIONS).resolve(request, null);
  }
}
