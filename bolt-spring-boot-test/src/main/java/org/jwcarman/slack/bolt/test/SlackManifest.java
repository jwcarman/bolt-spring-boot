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

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.context.ApplicationContext;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

/**
 * The manifest of a Slack app, to compare with the application's handlers in a test:
 *
 * <pre>{@code
 * @Test
 * void the_manifest_matches_the_handlers() {
 *   assertThat(SlackManifest.read(Path.of("manifest.json")).problems(context)).isEmpty();
 * }
 * }</pre>
 *
 * <p>Without the file, the test writes one from the handlers, and fails until every placeholder in
 * it is replaced. It never changes a file that exists.
 *
 * <p>The test compares the slash commands, shortcuts, events and workflow functions, with the names
 * of the functions' inputs and outputs. It checks the settings and scopes that these need, and the
 * fields that Slack requires. It does not look at the types of inputs and outputs.
 */
public final class SlackManifest {

  private static final String SETTINGS = "settings";

  private final Path file;
  private final JsonObject json;
  private final Set<String> handledElsewhere;

  private SlackManifest(Path file, JsonObject json, Set<String> handledElsewhere) {
    this.file = file;
    this.json = json;
    this.handledElsewhere = handledElsewhere;
  }

  /**
   * Reads a manifest.
   *
   * @param file the manifest as JSON, which {@link #problems} writes if it does not exist. A
   *     relative path starts at the directory of the module under test.
   * @return the manifest
   * @throws UncheckedIOException if the file exists and cannot be read
   * @throws IllegalArgumentException if it is not a JSON object
   */
  public static SlackManifest read(Path file) {
    if (Files.notExists(file)) {
      return new SlackManifest(file, new JsonObject(), Set.of());
    }
    try {
      return parse(Files.readString(file), file.toAbsolutePath().toString());
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /**
   * Parses a manifest.
   *
   * @param json the manifest as JSON
   * @return the manifest
   * @throws IllegalArgumentException if it is not a JSON object
   */
  public static SlackManifest parse(String json) {
    return parse(json, "The manifest");
  }

  private static SlackManifest parse(String json, String source) {
    try {
      return new SlackManifest(null, JsonParser.parseString(json).getAsJsonObject(), Set.of());
    } catch (JsonParseException | IllegalStateException e) {
      throw new IllegalArgumentException(source + " is not a JSON object", e);
    }
  }

  /**
   * Names what the manifest declares and no annotated method handles, because the application
   * registers a handler with Bolt's {@code App} itself.
   *
   * @param ids slash commands, callback IDs, and events as the manifest has them, such as {@code
   *     message.im}
   * @return the same manifest, without a problem for these. They replace any named before.
   */
  public SlackManifest handledElsewhere(String... ids) {
    return new SlackManifest(file, json, Set.of(ids));
  }

  /**
   * Compares the manifest with the methods that handle requests in the application's {@code
   * SlackController} beans. If its file did not exist, writes one for these methods.
   *
   * @param context the application
   * @return a description of everything that does not match, or an empty list
   * @throws UncheckedIOException if the file cannot be written
   */
  public List<String> problems(ApplicationContext context) {
    var handlers = new SlackHandlers(context);
    var starter = new ManifestStarter(handlers, context.getEnvironment());
    if (file != null) {
      return List.of(write(starter.manifest()));
    }
    var todos = ManifestFields.todos(json);
    if (!todos.isEmpty()) {
      return List.of("Replace every <TODO> in the manifest:" + lines(todos));
    }
    return Stream.concat(
            ManifestFields.missing(json).stream(),
            new ManifestCheck(this, handlers, starter).problems().stream())
        .toList();
  }

  /** Describes every method that the application called without a scope for it. */
  List<String> missingScopes(List<SlackApiCall> calls) {
    return calls.stream().flatMap(call -> missingScope(call).stream()).distinct().toList();
  }

  private Optional<String> missingScope(SlackApiCall call) {
    var who = call.isForUser() ? "user" : "bot";
    var needed = SlackScopes.ofMethod(who, call.method());
    var granted = scopes(who);
    if (needed.isEmpty() || needed.stream().anyMatch(granted::contains)) {
      return Optional.empty();
    }
    return Optional.of(
        "The application called %s, which needs the scope %s, but the manifest's oauth_config.scopes.%s has %s"
            .formatted(
                call.method(),
                String.join(" or ", needed),
                who,
                granted.isEmpty() ? "none" : "only " + String.join(", ", granted)));
  }

  private String write(JsonObject manifest) {
    try {
      Files.writeString(
          file, ManifestStarter.write(manifest) + "\n", StandardOpenOption.CREATE_NEW);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    return "%s did not exist. It now has a manifest for the handlers. Check it, replace every <TODO> and run the test again:%s"
        .formatted(file.toAbsolutePath(), lines(ManifestFields.todos(manifest)));
  }

  private static String lines(List<String> paths) {
    return paths.stream().map(path -> "\n  " + path).collect(Collectors.joining());
  }

  boolean isHandledElsewhere(String id) {
    return handledElsewhere.contains(id);
  }

  Set<String> commands() {
    return objects("features", "slash_commands")
        .flatMap(command -> text(command, "command").stream())
        .collect(Collectors.toSet());
  }

  /** The callback IDs of the shortcuts with a type, which is {@code global} or {@code message}. */
  Set<String> shortcuts(String type) {
    return objects("features", "shortcuts")
        .filter(shortcut -> text(shortcut, "type").filter(type::equals).isPresent())
        .flatMap(shortcut -> text(shortcut, "callback_id").stream())
        .collect(Collectors.toSet());
  }

  Set<String> events() {
    return Stream.of("bot", "user")
        .flatMap(who -> events(who).stream())
        .collect(Collectors.toSet());
  }

  /** The events that the app gets as a bot, or for a user who installed it. */
  Set<String> events(String who) {
    return names(SETTINGS, "event_subscriptions", who + "_events");
  }

  Set<String> scopes(String who) {
    return names("oauth_config", "scopes", who);
  }

  private Set<String> names(String... path) {
    return elements(path)
        .map(JsonElement::getAsString)
        .collect(Collectors.toCollection(TreeSet::new));
  }

  /** Slack takes a manifest that does not say its version for the first. */
  boolean isOfFirstVersion() {
    return "1"
        .equals(
            object("_metadata").flatMap(metadata -> text(metadata, "major_version")).orElse("1"));
  }

  /** The functions by callback ID. */
  Map<String, ManifestFunction> functions() {
    var functions = new LinkedHashMap<String, ManifestFunction>();
    object("functions")
        .ifPresent(
            declared ->
                declared
                    .asMap()
                    .forEach(
                        (id, function) ->
                            functions.put(
                                id,
                                new ManifestFunction(
                                    id, function.getAsJsonObject(), isOfFirstVersion()))));
    return functions;
  }

  /** A setting's value as text, which is {@code true} or {@code false} for a switch. */
  String setting(String name) {
    return object(SETTINGS).flatMap(settings -> text(settings, name)).orElse("false");
  }

  boolean isInteractive() {
    return object(SETTINGS, "interactivity")
        .flatMap(interactivity -> text(interactivity, "is_enabled"))
        .filter("true"::equals)
        .isPresent();
  }

  private Optional<JsonObject> object(String... path) {
    var found = Optional.of(json);
    for (var name : path) {
      found = found.map(parent -> parent.get(name)).flatMap(SlackManifest::asObject);
    }
    return found;
  }

  private Stream<JsonObject> objects(String... path) {
    return elements(path).map(SlackManifest::asObject).flatMap(Optional::stream);
  }

  /** The elements of an array in an object, or none without that array. */
  private Stream<JsonElement> elements(String... path) {
    var parent = new String[path.length - 1];
    System.arraycopy(path, 0, parent, 0, parent.length);
    return object(parent).map(object -> object.get(path[path.length - 1])).stream()
        .filter(JsonElement::isJsonArray)
        .map(JsonElement::getAsJsonArray)
        .map(JsonArray::asList)
        .flatMap(List::stream);
  }

  static Optional<JsonObject> asObject(JsonElement element) {
    return Optional.ofNullable(element)
        .filter(JsonElement::isJsonObject)
        .map(JsonElement::getAsJsonObject);
  }

  static Optional<String> text(JsonObject object, String name) {
    return Stream.of(name)
        .map(object::get)
        .filter(Objects::nonNull)
        .filter(JsonElement::isJsonPrimitive)
        .map(JsonElement::getAsString)
        .findFirst();
  }
}
