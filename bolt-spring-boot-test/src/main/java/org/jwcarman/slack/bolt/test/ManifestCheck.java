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

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.jwcarman.slack.bolt.annotation.Function;
import org.jwcarman.slack.bolt.annotation.GlobalShortcut;
import org.jwcarman.slack.bolt.annotation.MessageShortcut;
import org.jwcarman.slack.bolt.annotation.SlashCommand;
import org.jwcarman.slack.bolt.test.SlackHandlers.IdHandler;

import com.google.gson.JsonObject;
import com.slack.api.model.event.FunctionExecutedEvent;

/**
 * Compares a manifest with the annotated methods of an application. It cannot know which of the two
 * is right, so it describes the difference.
 */
final class ManifestCheck {

  /** Bolt handles these if the application turns on its handlers for revoked tokens. */
  private static final Set<String> HANDLED_BY_BOLT = Set.of("app_uninstalled", "tokens_revoked");

  private static final String GLOBAL = "global";

  private static final String HANDLES_EVENTS = "@Event or @Message";

  private static final String MESSAGE_EVENTS =
      "\"message.channels\", \"message.groups\", \"message.im\" or \"message.mpim\"";

  /** Something that both the manifest and the application have. */
  private record Kind(String name, String annotation, String section) {

    private String plural() {
      return Character.toUpperCase(name.charAt(0)) + name.substring(1) + "s";
    }
  }

  /** Writes what the manifest would need for a handler. */
  private interface ToJson {
    String write(IdHandler handler);
  }

  /** What only the code has: the method, and what the manifest would need for it. */
  private record Unmatched(String id, String where, String json) {}

  private final SlackManifest manifest;
  private final SlackHandlers handlers;
  private final ManifestStarter starter;
  private final List<String> problems = new ArrayList<>();

  ManifestCheck(SlackManifest manifest, SlackHandlers handlers, ManifestStarter starter) {
    this.manifest = manifest;
    this.handlers = handlers;
    this.starter = starter;
  }

  List<String> problems() {
    compare(
        new Kind("slash command", "@SlashCommand", "features.slash_commands"),
        handlers.withIds(SlashCommand.class),
        manifest.commands(),
        handler -> ManifestStarter.write(starter.command(handler)));
    compare(
        new Kind("global shortcut", "@GlobalShortcut", "features.shortcuts"),
        handlers.withIds(GlobalShortcut.class),
        manifest.shortcuts(GLOBAL),
        handler -> ManifestStarter.write(starter.shortcut(GLOBAL, handler)));
    compare(
        new Kind("message shortcut", "@MessageShortcut", "features.shortcuts"),
        handlers.withIds(MessageShortcut.class),
        manifest.shortcuts(SlackHandlers.MESSAGE),
        handler -> ManifestStarter.write(starter.shortcut(SlackHandlers.MESSAGE, handler)));
    compareEvents();
    compareFunctions();
    checkInteractivity();
    checkSocketMode();
    checkScopes();
    return List.copyOf(problems);
  }

  private void compare(Kind kind, List<IdHandler> ofKind, Set<String> declared, ToJson json) {
    var onlyInCode =
        ofKind.stream()
            .filter(handler -> declared.stream().noneMatch(handler::handles))
            .map(handler -> new Unmatched(handler.id(), handler.where(), json.write(handler)))
            .toList();
    var onlyInManifest =
        declared.stream()
            .filter(id -> ofKind.stream().noneMatch(handler -> handler.handles(id)))
            .toList();
    describe(kind, onlyInCode, onlyInManifest);
  }

  private void describe(Kind kind, List<Unmatched> onlyInCode, Collection<String> undeclared) {
    var onlyInManifest =
        undeclared.stream().filter(id -> !manifest.isHandledElsewhere(id)).sorted().toList();
    if (!onlyInCode.isEmpty() && !onlyInManifest.isEmpty()) {
      reportBoth(
          kind.plural() + " don't match:",
          onlyInCode.stream()
              .map(unmatched -> unmatched.id() + " (" + unmatched.where() + ")")
              .toList(),
          onlyInManifest);
      return;
    }
    for (var unmatched : onlyInCode) {
      report(
          """
          %s handles the %s %s, but the manifest doesn't declare it.
            If the app should have it, add to %s:
          %s
            If not, remove the handler.""",
          unmatched.where(),
          kind.name(),
          unmatched.id(),
          kind.section(),
          unmatched.json().indent(4).stripTrailing());
    }
    for (var id : onlyInManifest) {
      report(
          """
          The manifest declares the %s %s, but nothing handles it.
            Add a method with %s, or remove it from %s.""",
          kind.name(), id, kind.annotation(), kind.section());
    }
  }

  private void reportBoth(String title, List<String> onlyInCode, List<String> onlyInManifest) {
    report(
        """
        %s
          only in the code:     %s
          only in the manifest: %s""",
        title,
        String.join(", ", onlyInCode),
        onlyInManifest.isEmpty() ? "nothing" : String.join(", ", onlyInManifest));
  }

  private void compareEvents() {
    var handled = handlers.events();
    var subscribed = manifest.events();
    var types = subscribed.stream().map(ManifestCheck::typeOf).collect(Collectors.toSet());
    var onlyInCode =
        handled.entrySet().stream()
            .filter(event -> !types.contains(event.getKey()))
            .map(
                event ->
                    new Unmatched(
                        event.getKey(),
                        event.getValue(),
                        SlackHandlers.MESSAGE.equals(event.getKey())
                            ? MESSAGE_EVENTS
                            : "\"" + event.getKey() + "\""))
            .toList();
    var onlyInManifest =
        subscribed.stream()
            .filter(event -> !HANDLED_BY_BOLT.contains(event))
            .filter(event -> !isForFunctions(event))
            .filter(event -> !handled.containsKey(typeOf(event)))
            .toList();
    var ofBot = manifest.events("bot");
    describe(
        new Kind("event", HANDLES_EVENTS, "settings.event_subscriptions.bot_events"),
        onlyInCode,
        onlyInManifest.stream().filter(ofBot::contains).toList());
    describe(
        new Kind("event", HANDLES_EVENTS, "settings.event_subscriptions.user_events"),
        List.of(),
        onlyInManifest.stream().filter(event -> !ofBot.contains(event)).toList());
  }

  /** The functions have a comparison of their own. */
  private boolean isForFunctions(String event) {
    return FunctionExecutedEvent.TYPE_NAME.equals(event)
        && !(manifest.functions().isEmpty() && handlers.withIds(Function.class).isEmpty());
  }

  /** The manifest says where messages come from, such as {@code message.im}; the event does not. */
  private static String typeOf(String subscription) {
    return subscription.startsWith(SlackHandlers.MESSAGE + ".")
        ? SlackHandlers.MESSAGE
        : subscription;
  }

  private void compareFunctions() {
    var functions = manifest.functions();
    functions.values().stream().flatMap(ManifestFunction::problems).forEach(problems::add);

    var ofFunctions = handlers.withIds(Function.class);
    compare(
        new Kind("function", "@Function", "functions"),
        ofFunctions,
        functions.keySet(),
        handler -> {
          var function = new JsonObject();
          function.add(ManifestStarter.idOf(handler), starter.function(handler));
          return ManifestStarter.write(function)
              + (manifest.isOfFirstVersion() ? "\n(the format of _metadata.major_version 2)" : "");
        });
    ofFunctions.stream().findFirst().ifPresent(this::checkFunctionSettings);
    for (var function : functions.values()) {
      ofFunctions.stream()
          .filter(handler -> handler.handles(function.id()))
          .forEach(handler -> compareParameters(function, handler));
    }
  }

  private void checkFunctionSettings(IdHandler handler) {
    var needs = handler.where() + " handles a function, which needs ";
    if (!manifest.events().contains(FunctionExecutedEvent.TYPE_NAME)) {
      problems.add(needs + "function_executed in settings.event_subscriptions.bot_events");
    }
    Map<String, String> settings =
        new TreeMap<>(Map.of("org_deploy_enabled", "true", "function_runtime", "remote"));
    settings.forEach(
        (name, value) -> {
          if (!value.equals(manifest.setting(name))) {
            problems.add(needs + "settings." + name + " to be " + value);
          }
        });
  }

  private void compareParameters(ManifestFunction function, IdHandler handler) {
    var signature = FunctionSignature.of(handler.method());
    compareParameters("inputs", function, handler, signature.inputs(), Set.of());
    if (!signature.hasUnknownOutputs()) {
      compareParameters(
          "outputs", function, handler, signature.outputs(), function.requiredOutputs());
    }
  }

  private void compareParameters(
      String what,
      ManifestFunction function,
      IdHandler handler,
      List<FunctionSignature.Parameter> parameters,
      Set<String> required) {
    var onlyInManifest =
        new TreeSet<>(
            function.names(
                "inputs".equals(what) ? ManifestFunction.INPUTS : ManifestFunction.OUTPUTS));
    var onlyInCode = new ArrayList<String>();
    var declared = Set.copyOf(onlyInManifest);
    for (var parameter : parameters) {
      parameter
          .name()
          .findIn(declared)
          .ifPresentOrElse(
              onlyInManifest::remove, () -> onlyInCode.add(parameter.name().toString()));
    }
    if (!onlyInCode.isEmpty() || onlyInManifest.stream().anyMatch(required::contains)) {
      reportBoth(
          "The %s of the function %s don't match (%s):"
              .formatted(what, function.id(), handler.where()),
          onlyInCode.isEmpty() ? List.of("nothing") : onlyInCode,
          onlyInManifest.stream()
              .map(name -> required.contains(name) ? name + " (required)" : name)
              .toList());
    }
  }

  private void checkInteractivity() {
    if (!manifest.isInteractive()) {
      handlers
          .interaction()
          .ifPresent(
              where ->
                  report(
                      "%s needs interactivity, but settings.interactivity.is_enabled is not true",
                      where));
    }
  }

  private void checkSocketMode() {
    var enabled = "true".equals(manifest.setting("socket_mode_enabled"));
    if (starter.usesSocketMode() && !enabled) {
      report(
          "slack.app-token is set, so the application uses Socket Mode,"
              + " but settings.socket_mode_enabled is not true");
    }
    if (!starter.usesSocketMode() && enabled) {
      report(
          "slack.app-token is not set, so the application uses HTTP,"
              + " but settings.socket_mode_enabled is true");
    }
  }

  private void checkScopes() {
    checkEventScopes("bot");
    checkEventScopes("user");
    var commands =
        Stream.of(
                manifest.commands(),
                manifest.shortcuts(GLOBAL),
                manifest.shortcuts(SlackHandlers.MESSAGE))
            .flatMap(Set::stream)
            .findAny();
    if (commands.isPresent() && !manifest.scopes("bot").contains("commands")) {
      report("Slash commands and shortcuts need the scope commands in oauth_config.scopes.bot");
    }
  }

  private void checkEventScopes(String who) {
    var scopes = manifest.scopes(who);
    for (var event : manifest.events(who)) {
      var needed = SlackScopes.ofEvent(event);
      if (!needed.isEmpty() && needed.stream().noneMatch(scopes::contains)) {
        report(
            "The event %s needs the scope %s in oauth_config.scopes.%s",
            event, String.join(" or ", needed), who);
      }
    }
  }

  private void report(String format, Object... arguments) {
    problems.add(String.format(format, arguments));
  }
}
