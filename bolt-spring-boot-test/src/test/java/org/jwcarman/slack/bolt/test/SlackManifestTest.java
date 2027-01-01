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
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.jwcarman.slack.bolt.annotation.BlockAction;
import org.jwcarman.slack.bolt.annotation.BlockSuggestion;
import org.jwcarman.slack.bolt.annotation.DialogSuggestion;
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

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.slack.api.bolt.context.Context;
import com.slack.api.bolt.context.builtin.EventContext;
import com.slack.api.model.event.AppMentionEvent;
import com.slack.api.model.event.FunctionExecutedEvent;
import com.slack.api.model.event.MemberJoinedChannelEvent;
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

  /** A manifest with the one field that every app needs. */
  private static String manifest(String rest) {
    return "{\"display_information\": {\"name\": \"Test\"}" + rest + "}";
  }

  @SlackController
  static class Ids {
    @SlashCommand("${command:/ticket}")
    String command() {
      return "";
    }

    @GlobalShortcut("open-ticket")
    String global() {
      return "";
    }

    @MessageShortcut("quote")
    String message() {
      return "";
    }
  }

  @SlackController
  static class Patterns {
    @SlashCommand(pattern = "/admin-.*")
    String admin() {
      return "";
    }
  }

  @Nested
  class Commands_and_shortcuts {

    private static final String SETTINGS =
        """
        , "oauth_config": {"scopes": {"bot": ["commands"]}},
        "settings": {"interactivity": {"is_enabled": true}}""";

    private static final String MANIFEST =
        manifest(
            SETTINGS
                + """
                , "features": {
                  "slash_commands": [
                    {"command": "/ticket", "description": "Opens a ticket"}],
                  "shortcuts": [
                    {"type": "global", "callback_id": "open-ticket", "name": "Open", "description": "Opens"},
                    {"type": "message", "callback_id": "quote", "name": "Quote", "description": "Quotes"}]}""");

    @Test
    void match_by_id() {
      assertThat(problems(MANIFEST, Ids.class)).isEmpty();
    }

    @Test
    void match_by_pattern() {
      var manifest = MANIFEST.replace("/ticket", "/admin-users");

      assertThat(
              problems(
                  SlackManifest.parse(manifest).handledElsewhere("open-ticket", "quote"),
                  Map.of(),
                  Patterns.class))
          .isEmpty();
    }

    @Test
    void may_be_only_in_the_code() {
      assertThat(problems(manifest(SETTINGS), Ids.class))
          .containsExactly(
              """
              Ids.command handles the slash command /ticket, but the manifest doesn't declare it.
                If the app should have it, add to features.slash_commands:
                  {
                    "command": "/ticket",
                    "url": "https://<TODO>/slack/events",
                    "description": "<TODO>"
                  }
                If not, remove the handler.""",
              """
              Ids.global handles the global shortcut open-ticket, but the manifest doesn't declare it.
                If the app should have it, add to features.shortcuts:
                  {
                    "name": "Open ticket",
                    "type": "global",
                    "callback_id": "open-ticket",
                    "description": "<TODO>"
                  }
                If not, remove the handler.""",
              """
              Ids.message handles the message shortcut quote, but the manifest doesn't declare it.
                If the app should have it, add to features.shortcuts:
                  {
                    "name": "Quote",
                    "type": "message",
                    "callback_id": "quote",
                    "description": "<TODO>"
                  }
                If not, remove the handler.""");
    }

    @Test
    void may_be_only_in_the_manifest() {
      assertThat(problems(MANIFEST))
          .containsExactly(
              """
              The manifest declares the slash command /ticket, but nothing handles it.
                Add a method with @SlashCommand, or remove it from features.slash_commands.""",
              """
              The manifest declares the global shortcut open-ticket, but nothing handles it.
                Add a method with @GlobalShortcut, or remove it from features.shortcuts.""",
              """
              The manifest declares the message shortcut quote, but nothing handles it.
                Add a method with @MessageShortcut, or remove it from features.shortcuts.""");
    }

    @Test
    void may_have_a_handler_that_no_annotation_shows() {
      var manifest = SlackManifest.parse(MANIFEST).handledElsewhere("/ticket", "open-ticket");

      assertThat(problems(manifest, Map.of()))
          .singleElement()
          .asString()
          .startsWith("The manifest declares the message shortcut quote, but nothing handles it.");
    }

    @Test
    void show_both_sides_where_either_can_be_wrong() {
      var manifest = SlackManifest.parse(MANIFEST);

      assertThat(problems(manifest, Map.of("command", "/tikcet"), Ids.class, Patterns.class))
          .containsExactly(
              """
              Slash commands don't match:
                only in the code:     /tikcet (Ids.command), the pattern /admin-.* (Patterns.admin)
                only in the manifest: /ticket""");
    }

    @Test
    void need_a_scope() {
      assertThat(problems(MANIFEST.replace("[\"commands\"]", "[]"), Ids.class))
          .containsExactly(
              "Slash commands and shortcuts need the scope commands in oauth_config.scopes.bot");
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

  @SlackController
  static class Members {
    @Event(MemberJoinedChannelEvent.class)
    void joined() {
      // only its annotation counts
    }
  }

  @Nested
  class Events {

    private static String subscribedTo(String who, String event, String scope) {
      return manifest(
          """
          , "oauth_config": {"scopes": {"%s": ["%s"]}},
          "settings": {"event_subscriptions": {"%s_events": ["%s"]}}"""
              .formatted(who, scope, who, event));
    }

    @ParameterizedTest
    @ValueSource(strings = {"bot", "user"})
    void match_by_type(String who) {
      var manifest = subscribedTo(who, "app_mention", "app_mentions:read");

      assertThat(problems(manifest, Mentions.class)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(classes = {Messages.class, Changes.class})
    void of_messages_match_whatever_they_come_from(Class<?> controller) {
      assertThat(problems(subscribedTo("bot", "message.im", "im:history"), controller)).isEmpty();
    }

    @Test
    void may_be_only_in_the_code() {
      assertThat(problems(manifest(""), Mentions.class, Messages.class))
          .containsExactly(
              """
              Mentions.mention handles the event app_mention, but the manifest doesn't declare it.
                If the app should have it, add to settings.event_subscriptions.bot_events:
                  "app_mention"
                If not, remove the handler.""",
              """
              Messages.hello handles the event message, but the manifest doesn't declare it.
                If the app should have it, add to settings.event_subscriptions.bot_events:
                  "message.channels", "message.groups", "message.im" or "message.mpim"
                If not, remove the handler.""");
    }

    @Test
    void may_be_only_in_the_manifest() {
      var manifest = subscribedTo("bot", "message.im", "im:history");

      assertThat(problems(manifest))
          .containsExactly(
              """
              The manifest declares the event message.im, but nothing handles it.
                Add a method with @Event or @Message, or remove it from \
              settings.event_subscriptions.bot_events.""");
      assertThat(problems(SlackManifest.parse(manifest).handledElsewhere("message.im"), Map.of()))
          .isEmpty();
    }

    @Test
    void of_users_have_a_list_of_their_own() {
      assertThat(problems(subscribedTo("user", "app_mention", "app_mentions:read")))
          .containsExactly(
              """
              The manifest declares the event app_mention, but nothing handles it.
                Add a method with @Event or @Message, or remove it from \
              settings.event_subscriptions.user_events.""");
    }

    @ParameterizedTest
    @ValueSource(strings = {"app_uninstalled", "tokens_revoked"})
    void that_bolt_handles_need_no_handler(String event) {
      assertThat(problems(subscribedTo("bot", event, "chat:write"))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"bot", "user"})
    void need_a_scope(String who) {
      assertThat(problems(subscribedTo(who, "app_mention", "chat:write"), Mentions.class))
          .containsExactly(
              "The event app_mention needs the scope app_mentions:read in oauth_config.scopes."
                  + who);
    }

    @Test
    void need_only_one_of_several_scopes() {
      var event = "member_joined_channel";

      assertThat(problems(subscribedTo("bot", event, "groups:read"), Members.class)).isEmpty();
      assertThat(problems(subscribedTo("bot", event, "im:read"), Members.class))
          .containsExactly(
              "The event member_joined_channel needs the scope channels:read or groups:read or"
                  + " mpim:read in oauth_config.scopes.bot");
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
  static class MiscasedStep {
    @Function("create-ticket")
    Created create(@FunctionInput("Title") String title) {
      return new Created(title);
    }
  }

  @SlackController
  static class VoidStep {
    @Function("create-ticket")
    void create(String title) {
      // only its signature counts
    }
  }

  @SlackController
  static class LaterStep {
    @Function(value = "create-ticket", completesLater = true)
    void create(String title) {
      // only its signature counts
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
        , "settings": {"org_deploy_enabled": true, "function_runtime": "remote",
                       "event_subscriptions": {"bot_events": ["function_executed"]}}""";

    private static final String INPUTS =
        "\"title\": {\"type\": \"string\"}, \"prio\": {\"type\": \"integer\"}";
    private static final String OUTPUTS =
        "\"ticket_id\": {\"type\": \"string\", \"is_required\": true}";

    private static String function(String version, String inputs, String outputs) {
      return manifest(
          """
          %s %s, "functions": {"create-ticket": {"title": "Create", "description": "Creates",
             "input_parameters": {%s}, "output_parameters": {%s}}}"""
              .formatted(version, SETTINGS, inputs, outputs));
    }

    /** As in the manifest that Slack accepted when we tried it. */
    private static String second(String inputs, String outputs, String required) {
      return function(
          ", \"_metadata\": {\"major_version\": 2}",
          "\"properties\": {" + inputs + "}",
          "\"properties\": {" + outputs + "}, \"required\": [" + required + "]");
    }

    private static String first(String inputs, String outputs) {
      return function("", inputs, outputs);
    }

    @ParameterizedTest
    @ValueSource(classes = {RecordStep.class, ParameterStep.class, MapStep.class})
    void match_in_both_versions_of_the_manifest(Class<?> controller) {
      assertThat(problems(second(INPUTS, OUTPUTS, "\"ticket_id\""), controller)).isEmpty();
      assertThat(problems(first(INPUTS, OUTPUTS), controller)).isEmpty();
    }

    @Test
    void need_the_format_of_the_second_version_there() {
      var manifest = function(", \"_metadata\": {\"major_version\": 2}", INPUTS, OUTPUTS);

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

      assertThat(problems(first(inputs, OUTPUTS), RecordStep.class)).isEmpty();
    }

    @Test
    void need_a_title_a_description_and_both_kinds_of_parameters() {
      var manifest = manifest(SETTINGS + ", \"functions\": {\"create-ticket\": {}}");

      assertThat(problems(manifest, MapStep.class))
          .containsExactly(
              "functions.create-ticket.title is missing",
              "functions.create-ticket.description is missing",
              "functions.create-ticket needs input_parameters",
              "functions.create-ticket needs output_parameters",
              """
              The inputs of the function create-ticket don't match (MapStep.create):
                only in the code:     title
                only in the manifest: nothing""");
    }

    @ParameterizedTest
    @ValueSource(classes = {RecordStep.class, ParameterStep.class})
    void show_both_sides_of_the_names_that_do_not_match(Class<?> controller) {
      var manifest =
          second(
              "\"titel\": {\"type\": \"string\"}, \"priority\": {\"type\": \"integer\"}",
              "\"id\": {\"type\": \"string\"}, \"url\": {\"type\": \"string\"}",
              "\"id\"");

      assertThat(problems(manifest, controller))
          .containsExactly(
              """
              The inputs of the function create-ticket don't match (%s.create):
                only in the code:     title, prio
                only in the manifest: priority, titel"""
                  .formatted(controller.getSimpleName()),
              """
              The outputs of the function create-ticket don't match (%s.create):
                only in the code:     ticketId
                only in the manifest: id (required), url"""
                  .formatted(controller.getSimpleName()));
    }

    @Test
    void do_not_mention_the_second_version_to_a_manifest_that_has_it() {
      var manifest = manifest(SETTINGS + ", \"_metadata\": {\"major_version\": 2}");

      assertThat(problems(manifest, ParameterStep.class))
          .singleElement()
          .asString()
          .contains("add to functions:")
          .doesNotContain("major_version");
    }

    @Test
    void take_the_name_in_an_annotation_as_it_is() {
      assertThat(problems(second(INPUTS, OUTPUTS, "\"ticket_id\""), MiscasedStep.class))
          .containsExactly(
              """
              The inputs of the function create-ticket don't match (MiscasedStep.create):
                only in the code:     Title
                only in the manifest: prio, title""");
    }

    @Test
    void have_to_complete_with_the_required_outputs() {
      var manifest = second(INPUTS, OUTPUTS, "\"ticket_id\"");

      assertThat(problems(manifest, VoidStep.class))
          .containsExactly(
              """
              The outputs of the function create-ticket don't match (VoidStep.create):
                only in the code:     nothing
                only in the manifest: ticket_id (required)""");
      assertThat(problems(manifest, LaterStep.class)).isEmpty();
    }

    @Test
    void may_ignore_an_input_and_an_optional_output() {
      var unused = ", \"unused\": {\"type\": \"string\"}";

      assertThat(problems(second(INPUTS + unused, OUTPUTS + unused, ""), RecordStep.class))
          .isEmpty();
    }

    @Test
    void have_to_return_what_the_first_version_requires() {
      var outputs = OUTPUTS + ", \"url\": {\"type\": \"string\", \"is_required\": true}";

      assertThat(problems(first(INPUTS, outputs), RecordStep.class))
          .containsExactly(
              """
              The outputs of the function create-ticket don't match (RecordStep.create):
                only in the code:     nothing
                only in the manifest: url (required)""");
    }

    @Test
    void may_be_only_in_the_code() {
      assertThat(problems(manifest(""), ParameterStep.class))
          .containsExactly(
              """
              ParameterStep.create handles the function create-ticket, but the manifest doesn't declare it.
                If the app should have it, add to functions:
                  {
                    "create-ticket": {
                      "title": "Create ticket",
                      "description": "<TODO>",
                      "input_parameters": {
                        "properties": {
                          "title": {
                            "type": "string",
                            "title": "Title",
                            "description": "Title"
                          },
                          "prio": {
                            "type": "integer",
                            "title": "Prio",
                            "description": "Prio"
                          }
                        },
                        "required": [
                          "title",
                          "prio"
                        ]
                      },
                      "output_parameters": {
                        "properties": {
                          "ticket_id": {
                            "type": "string",
                            "title": "Ticket id",
                            "description": "Ticket id"
                          }
                        },
                        "required": [
                          "ticket_id"
                        ]
                      }
                    }
                  }
                  (the format of _metadata.major_version 2)
                If not, remove the handler.""",
              "ParameterStep.create handles a function, which needs function_executed in"
                  + " settings.event_subscriptions.bot_events",
              "ParameterStep.create handles a function, which needs settings.function_runtime to be"
                  + " remote",
              "ParameterStep.create handles a function, which needs settings.org_deploy_enabled to"
                  + " be true");
    }

    @Test
    void may_be_only_in_the_manifest() {
      assertThat(problems(second(INPUTS, OUTPUTS, "")))
          .containsExactly(
              """
              The manifest declares the function create-ticket, but nothing handles it.
                Add a method with @Function, or remove it from functions.""");
    }

    @Test
    void may_be_missing_while_the_manifest_has_their_event() {
      assertThat(problems(manifest(SETTINGS), ParameterStep.class))
          .singleElement()
          .asString()
          .startsWith("ParameterStep.create handles the function create-ticket, but");
    }

    @Test
    void may_all_be_missing_but_their_event() {
      assertThat(problems(manifest(SETTINGS)))
          .singleElement()
          .asString()
          .startsWith("The manifest declares the event function_executed, but nothing handles it.");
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
          "",
          ", \"settings\": {\"interactivity\": {\"is_enabled\": false}}",
          ", \"settings\": {\"interactivity\": {}}",
          ", \"settings\": []"
        })
    void have_to_turn_on_interactivity_for_a_button(String settings) {
      assertThat(problems(manifest(settings), Buttons.class))
          .containsExactly(
              "Buttons.approve needs interactivity, but settings.interactivity.is_enabled is not"
                  + " true");
    }

    @Test
    void with_interactivity_suit_a_button() {
      var manifest = manifest(", \"settings\": {\"interactivity\": {\"is_enabled\": true}}");

      assertThat(problems(manifest, Buttons.class)).isEmpty();
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = {
          "xapp-1 | true  |",
          "''     | false |",
          "xapp-1 | false | slack.app-token is set, so the application uses Socket Mode, but settings.socket_mode_enabled is not true",
          "''     | true  | slack.app-token is not set, so the application uses HTTP, but settings.socket_mode_enabled is true"
        })
    void have_to_agree_about_socket_mode(String appToken, boolean enabled, String problem) {
      var manifest =
          SlackManifest.parse(
              manifest(", \"settings\": {\"socket_mode_enabled\": %s}".formatted(enabled)));

      var problems = problems(manifest, Map.of("slack.app-token", appToken));

      assertThat(problems).isEqualTo(problem == null ? List.of() : List.of(problem));
    }
  }

  @Nested
  class Required_fields {

    @Test
    void are_reported_when_they_are_missing() {
      var manifest =
          SlackManifest.parse(
                  """
                  {"oauth_config": {"scopes": {"bot": ["commands"]}},
                   "features": {"bot_user": {"display_name": " "},
                                "slash_commands": [{"command": "/ticket"}],
                                "shortcuts": [{"type": "global", "callback_id": "open"}]}}""")
              .handledElsewhere("/ticket", "open");

      assertThat(problems(manifest, Map.of()))
          .containsExactly(
              "display_information.name is missing",
              "features.bot_user.display_name is missing",
              "features.slash_commands[0].description is missing",
              "features.shortcuts[0].name is missing",
              "features.shortcuts[0].description is missing");
    }

    @Test
    void must_not_be_left_to_do() {
      var manifest =
          """
          {"display_information": {"name": "TODO"},
           "features": {"slash_commands": [
             {"command": "/todo", "description": "<TODO>", "usage_hint": "TODO: buy milk", "url": "https://<TODO>/slack/events"}]},
           "settings": {"event_subscriptions": {"bot_events": ["<TODO: one of them>"]}}}""";

      assertThat(problems(manifest))
          .containsExactly(
              """
              Replace every <TODO> in the manifest:
                features.slash_commands[0].description
                features.slash_commands[0].url
                settings.event_subscriptions.bot_events[0]""");
    }
  }

  record Report(
      String title,
      long size,
      BigDecimal cost,
      boolean urgent,
      LocalDate dueDate,
      Instant createdAt,
      List<String> tags,
      int[] counts,
      Map<String, Object> details) {}

  @SlackController
  static class ReportStep {
    @Function("write-report")
    Report write(Set<LocalDate> days) {
      return null;
    }
  }

  @SlackController
  static class AnyFunction {
    @Event(FunctionExecutedEvent.class)
    void executed() {
      // only its annotation counts
    }
  }

  @SlackController
  static class Menus {
    @BlockSuggestion("cities")
    void cities() {
      // only its annotation counts
    }
  }

  @SlackController
  static class DialogMenus {
    @DialogSuggestion("cities")
    void cities() {
      // only its annotation counts
    }
  }

  @Nested
  class A_missing_file {

    @TempDir private Path directory;

    private JsonObject written(Map<String, Object> properties, Class<?>... controllers)
        throws Exception {
      var file = directory.resolve("manifest.json");
      problems(SlackManifest.read(file), properties, controllers);
      return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
    }

    @Test
    void is_written_for_the_handlers() {
      var file = directory.resolve("manifest.json");

      var problems =
          problems(
              SlackManifest.read(file),
              Map.of(
                  "spring.application.name", "tickets",
                  "slack.events-path", "/events",
                  "slack.client-id", "1.2"),
              Ids.class,
              Mentions.class,
              Messages.class);

      assertThat(problems)
          .containsExactly(
              file.toAbsolutePath()
                  + """
                   did not exist. It now has a manifest for the handlers. Check it, replace every \
                  <TODO> and run the test again:
                    features.shortcuts[0].description
                    features.shortcuts[1].description
                    features.slash_commands[0].url
                    features.slash_commands[0].description
                    oauth_config.redirect_urls[0]
                    oauth_config.scopes.bot[0]
                    settings.event_subscriptions.request_url
                    settings.event_subscriptions.bot_events[1]
                    settings.interactivity.request_url""");
      assertThat(file)
          .hasContent(
              """
              {
                "_metadata": {
                  "major_version": 2,
                  "minor_version": 1
                },
                "display_information": {
                  "name": "tickets"
                },
                "features": {
                  "bot_user": {
                    "display_name": "tickets",
                    "always_online": false
                  },
                  "shortcuts": [
                    {
                      "name": "Open ticket",
                      "type": "global",
                      "callback_id": "open-ticket",
                      "description": "<TODO>"
                    },
                    {
                      "name": "Quote",
                      "type": "message",
                      "callback_id": "quote",
                      "description": "<TODO>"
                    }
                  ],
                  "slash_commands": [
                    {
                      "command": "/ticket",
                      "url": "https://<TODO>/events",
                      "description": "<TODO>"
                    }
                  ]
                },
                "oauth_config": {
                  "redirect_urls": [
                    "https://<TODO>/slack/oauth_redirect"
                  ],
                  "scopes": {
                    "bot": [
                      "<TODO: channels:history, groups:history, im:history or mpim:history>",
                      "app_mentions:read",
                      "commands"
                    ]
                  }
                },
                "settings": {
                  "event_subscriptions": {
                    "request_url": "https://<TODO>/events",
                    "bot_events": [
                      "app_mention",
                      "<TODO: message.channels, message.groups, message.im or message.mpim>"
                    ]
                  },
                  "interactivity": {
                    "is_enabled": true,
                    "request_url": "https://<TODO>/events"
                  },
                  "org_deploy_enabled": false,
                  "socket_mode_enabled": false,
                  "token_rotation_enabled": false
                }
              }
              """);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "xapp-1"})
    void matches_the_handlers_once_nothing_is_left_to_do(String appToken) throws Exception {
      var file = directory.resolve("manifest.json");
      Map<String, Object> properties = Map.of("slack.app-token", appToken);
      Class<?>[] controllers = {
        Ids.class,
        Patterns.class,
        Mentions.class,
        Messages.class,
        Members.class,
        RecordStep.class,
        ReportStep.class,
        Buttons.class,
        Menus.class
      };
      problems(SlackManifest.read(file), properties, controllers);

      var filledIn =
          Files.readString(file)
              .replace("<TODO: one that matches /admin-.*>", "/admin-users")
              .replaceAll("<TODO: message.channels[^\"]*", "message.im")
              .replaceAll("<TODO: channels:history[^\"]*", "im:history")
              .replace("<TODO>", "example");

      assertThat(problems(SlackManifest.parse(filledIn), properties, controllers)).isEmpty();
    }

    @Test
    void gets_the_type_of_every_input_and_output() throws Exception {
      var function =
          written(Map.of(), ReportStep.class)
              .getAsJsonObject("functions")
              .getAsJsonObject("write-report");

      var outputs = function.getAsJsonObject("output_parameters").getAsJsonObject("properties");
      assertThat(outputs.asMap())
          .extractingFromEntries(
              output ->
                  output.getKey()
                      + " "
                      + output.getValue().getAsJsonObject().get("type").getAsString())
          .containsExactly(
              "title string",
              "size integer",
              "cost number",
              "urgent boolean",
              "due_date slack#/types/date",
              "created_at slack#/types/timestamp",
              "tags array",
              "counts array",
              "details object");
      assertThat(itemsOf(outputs, "tags")).isEqualTo("string");
      assertThat(itemsOf(outputs, "counts")).isEqualTo("integer");
      assertThat(
              itemsOf(
                  function.getAsJsonObject("input_parameters").getAsJsonObject("properties"),
                  "days"))
          .isEqualTo("slack#/types/date");
    }

    @Test
    void has_the_event_of_functions_only_once() throws Exception {
      var settings =
          written(Map.of(), AnyFunction.class, RecordStep.class).getAsJsonObject("settings");

      assertThat(settings.getAsJsonObject("event_subscriptions").getAsJsonArray("bot_events"))
          .hasToString("[\"function_executed\"]");
    }

    private static String itemsOf(JsonObject properties, String name) {
      return properties.getAsJsonObject(name).getAsJsonObject("items").get("type").getAsString();
    }

    @Test
    void leaves_the_outputs_in_a_map_and_a_pattern_to_do() throws Exception {
      assertThat(
              problems(
                  SlackManifest.parse(written(Map.of(), MapStep.class).toString()),
                  Map.of(),
                  MapStep.class))
          .singleElement()
          .asString()
          .contains(
              "\n  display_information.name",
              "\n  functions.<TODO: one that matches create-.*>\n",
              "create-.*>.output_parameters.properties.<TODO>\n");
    }

    @ParameterizedTest
    @ValueSource(classes = {Menus.class, DialogMenus.class})
    void has_a_url_for_the_options_of_a_menu(Class<?> controller) throws Exception {
      assertThat(
              written(Map.of(), controller)
                  .getAsJsonObject("settings")
                  .getAsJsonObject("interactivity")
                  .get("message_menu_options_url")
                  .getAsString())
          .isEqualTo("https://<TODO>/slack/events");
    }

    @SlackController
    static class LongName {
      @GlobalShortcut("open-a-ticket-for-the-printer")
      void open() {
        // only its annotation counts
      }
    }

    @SlackController
    static class AnyName {
      @GlobalShortcut(pattern = "open-a-ticket-for-.*")
      void open() {
        // only its annotation counts
      }
    }

    @ParameterizedTest
    @CsvSource({"LongName, <TODO: at most 24 characters>", "AnyName, <TODO>"})
    void leaves_a_shortcuts_name_to_do_if_the_id_does_not_make_one(String controller, String name)
        throws Exception {
      assertThat(
              written(Map.of(), Class.forName(A_missing_file.class.getName() + "$" + controller))
                  .getAsJsonObject("features")
                  .getAsJsonArray("shortcuts")
                  .get(0)
                  .getAsJsonObject()
                  .get("name")
                  .getAsString())
          .isEqualTo(name);
    }

    @Test
    void has_the_context_path_in_its_urls() throws Exception {
      var manifest =
          written(
              Map.of("server.servlet.context-path", "/app", "slack.client-id", "1.2"),
              Mentions.class);

      assertThat(manifest.toString())
          .contains(
              "\"https://<TODO>/app/slack/events\"", "\"https://<TODO>/app/slack/oauth_redirect\"");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "[]", "{"})
    void differs_from_one_that_is_not_an_object(String json) throws Exception {
      var file = Files.writeString(directory.resolve("manifest.json"), json);

      assertThatThrownBy(() -> SlackManifest.read(file))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessage(file.toAbsolutePath() + " is not a JSON object");
      assertThatThrownBy(() -> SlackManifest.parse(json))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessage("The manifest is not a JSON object");
    }

    @Test
    void cannot_be_written_to_a_missing_directory() {
      var manifest = SlackManifest.read(directory.resolve("missing/manifest.json"));
      Map<String, Object> properties = Map.of();

      assertThatThrownBy(() -> problems(manifest, properties))
          .isInstanceOf(UncheckedIOException.class);
    }

    @Test
    void stays_as_it_is_once_it_exists() throws Exception {
      var file = Files.writeString(directory.resolve("manifest.json"), manifest(""));

      assertThat(problems(SlackManifest.read(file), Map.of())).isEmpty();
      assertThat(file).hasContent(manifest(""));
    }

    @Test
    void differs_from_one_that_cannot_be_read() {
      assertThatThrownBy(() -> SlackManifest.read(directory))
          .isInstanceOf(UncheckedIOException.class);
    }
  }
}
