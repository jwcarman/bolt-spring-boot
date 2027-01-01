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
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.jwcarman.slack.bolt.annotation.BlockAction;
import org.jwcarman.slack.bolt.annotation.Event;
import org.jwcarman.slack.bolt.annotation.Function;
import org.jwcarman.slack.bolt.annotation.GlobalShortcut;
import org.jwcarman.slack.bolt.annotation.Message;
import org.jwcarman.slack.bolt.annotation.MessageShortcut;
import org.jwcarman.slack.bolt.annotation.SlackController;
import org.jwcarman.slack.bolt.annotation.SlashCommand;
import org.jwcarman.slack.bolt.annotation.bind.FunctionInput;
import org.jwcarman.slack.bolt.annotation.bind.TeamId;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;

import com.slack.api.bolt.context.Context;
import com.slack.api.bolt.context.builtin.EventContext;
import com.slack.api.model.event.AppMentionEvent;
import com.slack.api.model.event.FunctionExecutedEvent;
import com.slack.api.model.event.MessageChangedEvent;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class SlackManifestTest {

  private static List<String> problems(
      SlackManifest manifest, Map<String, Object> properties, Class<?>... controllers) {
    try (var context = new AnnotationConfigApplicationContext()) {
      context
          .getEnvironment()
          .getPropertySources()
          .addFirst(new MapPropertySource("test", properties));
      if (controllers.length > 0) {
        context.register(controllers);
      }
      context.refresh();
      return manifest.problems(context);
    }
  }

  private static List<String> problems(String manifest, Class<?>... controllers) {
    return problems(SlackManifest.parse(manifest), Map.of(), controllers);
  }

  @Test
  void a_manifest_can_come_from_a_file(@TempDir Path directory) throws Exception {
    var file = Files.writeString(directory.resolve("manifest.json"), "{}");

    assertThat(problems(SlackManifest.read(file), Map.of())).isEmpty();
  }

  @Test
  void a_missing_file_is_an_error(@TempDir Path directory) {
    var file = directory.resolve("manifest.json");

    assertThatThrownBy(() -> SlackManifest.read(file)).isInstanceOf(UncheckedIOException.class);
  }

  @SlackController
  static class Ids {
    @SlashCommand("${command:/ticket}")
    String command() {
      return "";
    }

    @SlashCommand(pattern = "/admin-.*")
    String admin() {
      return "";
    }

    @GlobalShortcut("open")
    String global() {
      return "";
    }

    @MessageShortcut("quote")
    String message() {
      return "";
    }
  }

  @Nested
  class Commands_and_shortcuts {

    private static final String MANIFEST =
        """
        {"features": {
           "slash_commands": [{"command": "/ticket"}, {"command": "/admin-users"}],
           "shortcuts": [{"type": "global", "callback_id": "open"},
                         {"type": "message", "callback_id": "quote"}]},
         "settings": {"interactivity": {"is_enabled": true}}}""";

    @Test
    void match_by_id_and_by_pattern() {
      assertThat(problems(MANIFEST, Ids.class)).isEmpty();
    }

    @Test
    void may_be_missing_in_the_manifest() {
      assertThat(problems("{\"settings\": {\"interactivity\": {\"is_enabled\": true}}}", Ids.class))
          .containsExactly(
              "No slash command in the manifest for the pattern /admin-.* (Ids.admin)",
              "No slash command in the manifest for /ticket (Ids.command)",
              "No global shortcut in the manifest for open (Ids.global)",
              "No message shortcut in the manifest for quote (Ids.message)");
    }

    @Test
    void may_be_missing_in_the_application() {
      assertThat(problems(MANIFEST))
          .containsExactly(
              "No handler for the slash command /admin-users",
              "No handler for the slash command /ticket",
              "No handler for the global shortcut open",
              "No handler for the message shortcut quote");
    }

    @Test
    void may_have_a_handler_that_no_annotation_shows() {
      var manifest =
          SlackManifest.parse(MANIFEST).handledElsewhere("/ticket", "/admin-users", "open");

      assertThat(problems(manifest, Map.of()))
          .containsExactly("No handler for the message shortcut quote");
    }

    @Test
    void have_their_placeholders_replaced() {
      var manifest = SlackManifest.parse(MANIFEST);

      assertThat(problems(manifest, Map.of("command", "/bug"), Ids.class))
          .containsExactly(
              "No slash command in the manifest for /bug (Ids.command)",
              "No handler for the slash command /ticket");
    }
  }

  @SlackController
  static class Mentions {
    @Event(AppMentionEvent.class)
    void mention() {
      // only its annotation counts
    }
  }

  @SlackController
  static class Changes {
    @Event(MessageChangedEvent.class)
    void changed() {
      // only its annotation counts
    }
  }

  @SlackController
  static class Messages {
    @Message("hello")
    void hello() {
      // only its annotation counts
    }
  }

  @Nested
  class Events {

    private static String subscribedTo(String list, String event) {
      return "{\"settings\": {\"event_subscriptions\": {\"%s\": [\"%s\"]}}}".formatted(list, event);
    }

    @ParameterizedTest
    @ValueSource(strings = {"bot_events", "user_events"})
    void match_by_type(String list) {
      assertThat(problems(subscribedTo(list, "app_mention"), Mentions.class)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(classes = {Messages.class, Changes.class})
    void of_messages_match_whatever_they_come_from(Class<?> controller) {
      assertThat(problems(subscribedTo("bot_events", "message.im"), controller)).isEmpty();
    }

    @Test
    void may_be_missing_in_the_manifest() {
      assertThat(problems("{}", Mentions.class, Messages.class))
          .containsExactly(
              "settings.event_subscriptions.bot_events needs app_mention (Mentions.mention)",
              "settings.event_subscriptions.bot_events needs message.channels, message.groups,"
                  + " message.im or message.mpim (Messages.hello)");
    }

    @Test
    void may_be_missing_in_the_application() {
      var manifest = subscribedTo("bot_events", "message.im");

      assertThat(problems(manifest)).containsExactly("No handler for the event message.im");
      assertThat(problems(SlackManifest.parse(manifest).handledElsewhere("message.im"), Map.of()))
          .isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"app_uninstalled", "tokens_revoked"})
    void that_bolt_handles_need_no_handler(String event) {
      assertThat(problems(subscribedTo("bot_events", event))).isEmpty();
    }
  }

  record NewTicket(String title, @FunctionInput("prio") int priority) {}

  record Created(String ticketId) {}

  @SlackController
  static class RecordStep {
    @Function("create-ticket")
    Created create(
        NewTicket ticket,
        @TeamId String team,
        FunctionExecutedEvent event,
        EventContext eventContext,
        Context context) {
      return new Created(ticket.title());
    }
  }

  @SlackController
  static class ParameterStep {
    @Function("create-ticket")
    Created create(String title, @FunctionInput("prio") int priority) {
      return new Created(title);
    }
  }

  @SlackController
  static class MapStep {
    @Function(pattern = "create-.*")
    Map<String, Object> create(String title) {
      return Map.of("ticket_id", title);
    }
  }

  @Nested
  class Functions {

    private static final String SETTINGS =
        """
        "settings": {"org_deploy_enabled": true, "function_runtime": "remote",
                     "event_subscriptions": {"bot_events": ["function_executed"]}}""";

    /** As in the manifest that Slack accepted when we tried it. */
    private static String second(String inputs, String outputs, String required) {
      return """
      {"_metadata": {"major_version": 2}, %s, "functions": {"create-ticket": {
         "input_parameters": {"properties": {%s}},
         "output_parameters": {"properties": {%s}, "required": [%s]}}}}"""
          .formatted(SETTINGS, inputs, outputs, required);
    }

    private static String first(String metadata, String inputs, String outputs) {
      return """
      {%s %s, "functions": {"create-ticket": {
         "input_parameters": {%s}, "output_parameters": {%s}}}}"""
          .formatted(metadata, SETTINGS, inputs, outputs);
    }

    private static final String INPUTS =
        "\"title\": {\"type\": \"string\"}, \"prio\": {\"type\": \"integer\"}";
    private static final String OUTPUTS =
        "\"ticket_id\": {\"type\": \"string\", \"is_required\": true}";

    @ParameterizedTest
    @ValueSource(classes = {RecordStep.class, ParameterStep.class, MapStep.class})
    void match_in_both_versions_of_the_manifest(Class<?> controller) {
      assertThat(problems(second(INPUTS, OUTPUTS, "\"ticket_id\""), controller)).isEmpty();
      assertThat(problems(first("", INPUTS, OUTPUTS), controller)).isEmpty();
    }

    @Test
    void need_the_format_of_the_second_version_there() {
      var manifest = first("\"_metadata\": {\"major_version\": 2},", INPUTS, OUTPUTS);

      assertThat(problems(manifest, RecordStep.class))
          .containsExactly(
              "functions.create-ticket.input_parameters has to have its parameters in properties,"
                  + " as the manifest is of version 2",
              "functions.create-ticket.output_parameters has to have its parameters in properties,"
                  + " as the manifest is of version 2");
    }

    @Test
    void need_the_second_version_for_its_format() {
      var manifest =
          second(INPUTS, OUTPUTS, "").replace("\"major_version\": 2", "\"major_version\": 1");

      assertThat(problems(manifest, RecordStep.class))
          .containsExactly(
              "functions.create-ticket.input_parameters has properties, which needs"
                  + " _metadata.major_version 2",
              "functions.create-ticket.output_parameters has properties, which needs"
                  + " _metadata.major_version 2");
    }

    @Test
    void can_have_an_input_called_properties_in_the_first_version() {
      var inputs = INPUTS + ", \"properties\": {\"type\": \"string\"}";

      assertThat(problems(first("", inputs, OUTPUTS), RecordStep.class)).isEmpty();
    }

    @Test
    void need_both_kinds_of_parameters() {
      var manifest = "{" + SETTINGS + ", \"functions\": {\"create-ticket\": {}}}";

      assertThat(problems(manifest, MapStep.class))
          .containsExactly(
              "functions.create-ticket needs input_parameters",
              "functions.create-ticket needs output_parameters",
              "functions.create-ticket has no input for title (MapStep.create), only []");
    }

    @ParameterizedTest
    @ValueSource(classes = {RecordStep.class, ParameterStep.class})
    void report_every_name_that_does_not_match(Class<?> controller) {
      var manifest =
          second(
              "\"titel\": {\"type\": \"string\"}, \"priority\": {\"type\": \"integer\"}",
              "\"id\": {\"type\": \"string\"}, \"url\": {\"type\": \"string\"}",
              "\"id\"");
      var where = "(" + controller.getSimpleName() + ".create), only ";

      assertThat(problems(manifest, controller))
          .containsExactly(
              "functions.create-ticket has no input for title " + where + "[priority, titel]",
              "functions.create-ticket has no input for prio " + where + "[priority, titel]",
              "functions.create-ticket has no output for ticketId " + where + "[id, url]",
              "functions.create-ticket requires the output id, which "
                  + controller.getSimpleName()
                  + ".create does not return");
    }

    @Test
    void report_an_output_that_the_first_version_requires() {
      var outputs = OUTPUTS + ", \"url\": {\"type\": \"string\", \"is_required\": true}";

      assertThat(problems(first("", INPUTS, outputs), RecordStep.class))
          .containsExactly(
              "functions.create-ticket requires the output url, which RecordStep.create does not"
                  + " return");
    }

    @Test
    void may_be_missing_in_the_manifest_with_their_settings() {
      assertThat(problems("{}", RecordStep.class))
          .containsExactly(
              "settings.event_subscriptions.bot_events needs function_executed (RecordStep.create)",
              "No function in the manifest for create-ticket (RecordStep.create)",
              "settings.org_deploy_enabled has to be true for functions",
              "settings.function_runtime has to be remote for functions");
    }

    @Test
    void may_be_missing_in_the_application() {
      var manifest = second(INPUTS, OUTPUTS, "");

      assertThat(problems(manifest))
          .containsExactly(
              "No handler for the event function_executed",
              "No handler for the function create-ticket");
    }

    @Test
    void may_have_others_beside_them() {
      var manifest =
          first(
              "",
              INPUTS,
              OUTPUTS + "}}, \"other\": {\"input_parameters\": {}, \"output_parameters\": {");

      assertThat(problems(manifest, RecordStep.class))
          .containsExactly("No handler for the function other");
    }
  }

  @SlackController
  static class Buttons {
    @BlockAction("approve")
    void approve() {
      // only its annotation counts
    }
  }

  @Nested
  class Settings {

    @ParameterizedTest
    @ValueSource(
        strings = {
          "{}",
          "{\"settings\": {\"interactivity\": {\"is_enabled\": false}}}",
          "{\"settings\": {\"interactivity\": {}}}",
          "{\"settings\": []}"
        })
    void have_to_turn_on_interactivity_for_a_button(String manifest) {
      assertThat(problems(manifest, Buttons.class))
          .containsExactly("settings.interactivity.is_enabled has to be true (Buttons.approve)");
    }

    @Test
    void with_interactivity_suit_a_button() {
      assertThat(
              problems(
                  "{\"settings\": {\"interactivity\": {\"is_enabled\": true}}}", Buttons.class))
          .isEmpty();
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = {
          "xapp-1 | true  |",
          "''     | false |",
          "xapp-1 | false | settings.socket_mode_enabled has to be true with slack.app-token",
          "''     | true  | settings.socket_mode_enabled has to be false without slack.app-token"
        })
    void have_to_agree_about_socket_mode(String appToken, boolean enabled, String problem) {
      var manifest =
          SlackManifest.parse("{\"settings\": {\"socket_mode_enabled\": %s}}".formatted(enabled));

      var problems = problems(manifest, Map.of("slack.app-token", appToken));

      assertThat(problems).isEqualTo(problem == null ? List.of() : List.of(problem));
    }
  }
}
