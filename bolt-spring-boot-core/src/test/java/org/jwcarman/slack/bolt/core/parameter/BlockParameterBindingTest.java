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

import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.jwcarman.slack.bolt.annotation.bind.ActionId;
import org.jwcarman.slack.bolt.annotation.bind.Block;
import org.jwcarman.slack.bolt.core.TestRequests;
import org.springframework.core.convert.support.DefaultConversionService;

import com.slack.api.model.File;
import com.slack.api.model.block.RichTextBlock;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class BlockParameterBindingTest {

  private final DefaultConversionService conversionService = new DefaultConversionService();

  public record SimpleForm(String title, String description) {}

  @Test
  void binds_record_from_view_state() {
    var binding = new BlockParameterBinding("simple-form", SimpleForm.class, conversionService);
    var req =
        TestRequests.viewSubmission(
            """
        {"user":{"id":"U1","name":"bob"},"team":{"id":"T1"},"view":{"state":{"values":{
          "simple-form":{"title":{"type":"plain_text_input","value":"My Title"},"description":{"type":"plain_text_input","value":"My Desc"}}
        }}}}""");

    var form = (SimpleForm) binding.resolve(req, null);
    assertThat(form.title()).isEqualTo("My Title");
    assertThat(form.description()).isEqualTo("My Desc");
  }

  @Test
  void binds_with_convention_based_block_name() {
    // Java name "simpleForm" should match "simple-form" via kebab-case
    var binding = new BlockParameterBinding("simpleForm", SimpleForm.class, conversionService);
    var req =
        TestRequests.viewSubmission(
            """
        {"user":{"id":"U1","name":"bob"},"team":{"id":"T1"},"view":{"state":{"values":{
          "simple-form":{"title":{"type":"plain_text_input","value":"Kebab"},"description":{"type":"plain_text_input","value":"Match"}}
        }}}}""");

    var form = (SimpleForm) binding.resolve(req, null);
    assertThat(form.title()).isEqualTo("Kebab");
  }

  public record TypedForm(String name, Integer age) {}

  @Test
  void converts_types_via_conversion_service() {
    var binding = new BlockParameterBinding("typed-form", TypedForm.class, conversionService);
    var req =
        TestRequests.viewSubmission(
            """
        {"user":{"id":"U1","name":"bob"},"team":{"id":"T1"},"view":{"state":{"values":{
          "typed-form":{"name":{"type":"plain_text_input","value":"James"},"age":{"type":"plain_text_input","value":"42"}}
        }}}}""");

    var form = (TypedForm) binding.resolve(req, null);
    assertThat(form.name()).isEqualTo("James");
    assertThat(form.age()).isEqualTo(42);
  }

  @Test
  void handles_date_picker() {
    var binding = new BlockParameterBinding("date-block", DateForm.class, conversionService);
    var req =
        TestRequests.viewSubmission(
            """
        {"user":{"id":"U1","name":"bob"},"team":{"id":"T1"},"view":{"state":{"values":{
          "date-block":{"selected":{"type":"datepicker","selected_date":"2026-04-04"}}
        }}}}""");

    var form = (DateForm) binding.resolve(req, null);
    assertThat(form.selected()).isEqualTo("2026-04-04");
  }

  public record DateForm(String selected) {}

  @Test
  void handles_static_select() {
    var binding = new BlockParameterBinding("select-block", SelectForm.class, conversionService);
    var req =
        TestRequests.viewSubmission(
            """
        {"user":{"id":"U1","name":"bob"},"team":{"id":"T1"},"view":{"state":{"values":{
          "select-block":{"priority":{"type":"static_select","selected_option":{"value":"high"}}}
        }}}}""");

    var form = (SelectForm) binding.resolve(req, null);
    assertThat(form.priority()).isEqualTo("high");
  }

  public record SelectForm(String priority) {}

  public record SingleField(String value) {}

  static Stream<Arguments> singleValueInputTypes() {
    return Stream.of(
        Arguments.of(
            "timepicker", "{\"type\":\"timepicker\",\"selected_time\":\"14:30\"}", "14:30"),
        Arguments.of(
            "users_select", "{\"type\":\"users_select\",\"selected_user\":\"U999\"}", "U999"),
        Arguments.of(
            "conversations_select",
            "{\"type\":\"conversations_select\",\"selected_conversation\":\"C999\"}",
            "C999"),
        Arguments.of(
            "channels_select",
            "{\"type\":\"channels_select\",\"selected_channel\":\"C888\"}",
            "C888"),
        Arguments.of(
            "url_text_input",
            "{\"type\":\"url_text_input\",\"value\":\"https://example.com\"}",
            "https://example.com"),
        Arguments.of(
            "email_text_input",
            "{\"type\":\"email_text_input\",\"value\":\"bob@example.com\"}",
            "bob@example.com"),
        Arguments.of(
            "external_select",
            "{\"type\":\"external_select\",\"selected_option\":{\"value\":\"ext-val\"}}",
            "ext-val"));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("singleValueInputTypes")
  void handles_single_value_input_type(String typeName, String valueJson, String expected) {
    var binding = new BlockParameterBinding("b", SingleField.class, conversionService);
    var req =
        TestRequests.viewSubmission(
            """
        {"user":{"id":"U1","name":"bob"},"team":{"id":"T1"},"view":{"state":{"values":{
          "b":{"value":%s}
        }}}}"""
                .formatted(valueJson));
    var form = (SingleField) binding.resolve(req, null);
    assertThat(form.value()).isEqualTo(expected);
  }

  @Test
  void handles_number_input_with_conversion() {
    var binding = new BlockParameterBinding("b", TypedForm.class, conversionService);
    var req =
        TestRequests.viewSubmission(
            """
        {"user":{"id":"U1","name":"bob"},"team":{"id":"T1"},"view":{"state":{"values":{
          "b":{"name":{"type":"plain_text_input","value":"Item"},"age":{"type":"number_input","value":"7"}}
        }}}}""");
    var form = (TypedForm) binding.resolve(req, null);
    assertThat(form.age()).isEqualTo(7);
  }

  public record ListField(List<String> value) {}

  static Stream<Arguments> multiValueInputTypes() {
    return Stream.of(
        Arguments.of(
            "multi_static_select",
            "{\"type\":\"multi_static_select\",\"selected_options\":[{\"value\":\"a\"},{\"value\":\"b\"}]}",
            List.of("a", "b")),
        Arguments.of(
            "multi_external_select",
            "{\"type\":\"multi_external_select\",\"selected_options\":[{\"value\":\"x\"},{\"value\":\"y\"}]}",
            List.of("x", "y")),
        Arguments.of(
            "multi_users_select",
            "{\"type\":\"multi_users_select\",\"selected_users\":[\"U1\",\"U2\"]}",
            List.of("U1", "U2")),
        Arguments.of(
            "multi_conversations_select",
            "{\"type\":\"multi_conversations_select\",\"selected_conversations\":[\"C1\",\"C2\"]}",
            List.of("C1", "C2")),
        Arguments.of(
            "multi_channels_select",
            "{\"type\":\"multi_channels_select\",\"selected_channels\":[\"C3\",\"C4\"]}",
            List.of("C3", "C4")));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("multiValueInputTypes")
  void handles_multi_value_input_type(String typeName, String valueJson, List<String> expected) {
    var binding = new BlockParameterBinding("b", ListField.class, conversionService);
    var req =
        TestRequests.viewSubmission(
            """
        {"user":{"id":"U1","name":"bob"},"team":{"id":"T1"},"view":{"state":{"values":{
          "b":{"value":%s}
        }}}}"""
                .formatted(valueJson));
    var form = (ListField) binding.resolve(req, null);
    assertThat(form.value()).containsExactlyElementsOf(expected);
  }

  public record RichTextField(RichTextBlock value) {}

  @Test
  void handles_rich_text_input() {
    var binding = new BlockParameterBinding("b", RichTextField.class, conversionService);
    var req =
        TestRequests.viewSubmission(
            """
        {"user":{"id":"U1","name":"bob"},"team":{"id":"T1"},"view":{"state":{"values":{
          "b":{"value":{"type":"rich_text_input","rich_text_value":{"type":"rich_text","block_id":"blk","elements":[]}}}
        }}}}""");
    var form = (RichTextField) binding.resolve(req, null);
    assertThat(form.value()).isNotNull();
  }

  public record FileField(List<File> value) {}

  @Test
  void handles_file_input() {
    var binding = new BlockParameterBinding("b", FileField.class, conversionService);
    var req =
        TestRequests.viewSubmission(
            """
        {"user":{"id":"U1","name":"bob"},"team":{"id":"T1"},"view":{"state":{"values":{
          "b":{"value":{"type":"file_input","files":[{"id":"F1","name":"test.txt"}]}}
        }}}}""");
    var form = (FileField) binding.resolve(req, null);
    assertThat(form.value()).hasSize(1);
    assertThat(form.value().get(0).getId()).isEqualTo("F1");
  }

  // --- @ActionId tests ---

  public record ActionIdForm(@ActionId("custom-action") String title) {}

  @Test
  void binds_with_explicit_action_id() {
    var binding = new BlockParameterBinding("b", ActionIdForm.class, conversionService);
    var req =
        TestRequests.viewSubmission(
            """
        {"user":{"id":"U1","name":"bob"},"team":{"id":"T1"},"view":{"state":{"values":{
          "b":{"custom-action":{"type":"plain_text_input","value":"Explicit"}}
        }}}}""");
    var form = (ActionIdForm) binding.resolve(req, null);
    assertThat(form.title()).isEqualTo("Explicit");
  }

  @Test
  void throws_when_explicit_action_id_not_found() {
    var binding = new BlockParameterBinding("b", ActionIdForm.class, conversionService);
    var req =
        TestRequests.viewSubmission(
            """
        {"user":{"id":"U1","name":"bob"},"team":{"id":"T1"},"view":{"state":{"values":{
          "b":{"wrong-action":{"type":"plain_text_input","value":"x"}}
        }}}}""");
    assertThatThrownBy(() -> binding.resolve(req, null))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("custom-action");
  }

  record OtherBlock(@Block("other") String title) {}

  @Test
  void rejects_a_record_that_names_other_blocks() {
    assertThatThrownBy(() -> new BlockParameterBinding("b", OtherBlock.class, conversionService))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("Use @Form");
  }

  // --- Name resolution coverage ---

  @Test
  void resolves_by_snake_case() {
    // Record field "firstName" should match "first_name"
    var binding = new BlockParameterBinding("b", FirstNameForm.class, conversionService);
    var req =
        TestRequests.viewSubmission(
            """
        {"user":{"id":"U1","name":"bob"},"team":{"id":"T1"},"view":{"state":{"values":{
          "b":{"first_name":{"type":"plain_text_input","value":"Snake"}}
        }}}}""");
    var form = (FirstNameForm) binding.resolve(req, null);
    assertThat(form.firstName()).isEqualTo("Snake");
  }

  public record FirstNameForm(String firstName) {}

  @Test
  void resolves_by_case_insensitive() {
    // Record field "title" should match "TITLE"
    var binding = new BlockParameterBinding("b", SingleField.class, conversionService);
    var req =
        TestRequests.viewSubmission(
            """
        {"user":{"id":"U1","name":"bob"},"team":{"id":"T1"},"view":{"state":{"values":{
          "b":{"VALUE":{"type":"plain_text_input","value":"CaseMatch"}}
        }}}}""");
    var form = (SingleField) binding.resolve(req, null);
    assertThat(form.value()).isEqualTo("CaseMatch");
  }

  @Test
  void resolve_name_returns_empty_when_no_match() {
    // Directly test the static method
    var result = InputField.resolveName("myField", Set.of("unrelated"));
    assertThat(result).isEmpty();
  }

  @Test
  void handles_unknown_input_type() {
    var binding = new BlockParameterBinding("b", SingleField.class, conversionService);
    var req =
        TestRequests.viewSubmission(
            """
        {"user":{"id":"U1","name":"bob"},"team":{"id":"T1"},"view":{"state":{"values":{
          "b":{"value":{"type":"future_widget","value":"x"}}
        }}}}""");
    assertThatThrownBy(() -> binding.resolve(req, null))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("future_widget");
  }

  @Test
  void throws_when_block_not_found() {
    var binding = new BlockParameterBinding("missing-block", SimpleForm.class, conversionService);
    var req =
        TestRequests.viewSubmission(
            """
        {"user":{"id":"U1","name":"bob"},"team":{"id":"T1"},"view":{"state":{"values":{
          "other-block":{"field":{"type":"plain_text_input","value":"x"}}
        }}}}""");

    assertThatThrownBy(() -> binding.resolve(req, null))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("missing-block");
  }

  @Test
  void throws_when_field_not_found() {
    var binding = new BlockParameterBinding("my-block", SimpleForm.class, conversionService);
    var req =
        TestRequests.viewSubmission(
            """
        {"user":{"id":"U1","name":"bob"},"team":{"id":"T1"},"view":{"state":{"values":{
          "my-block":{"other-field":{"type":"plain_text_input","value":"x"}}
        }}}}""");

    assertThatThrownBy(() -> binding.resolve(req, null))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("title");
  }

  @Test
  void throws_for_unsupported_request_type() {
    var binding = new BlockParameterBinding("block", SimpleForm.class, conversionService);
    var req = TestRequests.slashCommand("text=hello");

    assertThatThrownBy(() -> binding.resolve(req, null))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
