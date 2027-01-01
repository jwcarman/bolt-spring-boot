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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.context.ApplicationContext;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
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
 * <p>It compares the slash commands, shortcuts, events and workflow functions, with the names of
 * the functions' inputs and outputs, and the settings that these, interactivity and Socket Mode
 * need. It does not look at the scopes or the types of inputs and outputs.
 */
public final class SlackManifest {

  private static final String SETTINGS = "settings";

  private final JsonObject json;
  private final Set<String> handledElsewhere;

  private SlackManifest(JsonObject json, Set<String> handledElsewhere) {
    this.json = json;
    this.handledElsewhere = handledElsewhere;
  }

  /**
   * Reads a manifest.
   *
   * @param file the manifest as JSON. A relative path starts at the directory of the module under
   *     test.
   * @return the manifest
   * @throws UncheckedIOException if the file cannot be read
   */
  public static SlackManifest read(Path file) {
    try {
      return parse(Files.readString(file));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /**
   * Parses a manifest.
   *
   * @param json the manifest as JSON
   * @return the manifest
   */
  public static SlackManifest parse(String json) {
    return new SlackManifest(JsonParser.parseString(json).getAsJsonObject(), Set.of());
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
    return new SlackManifest(json, Set.of(ids));
  }

  /**
   * Compares the manifest with the methods that handle requests in the application's {@code
   * SlackController} beans.
   *
   * @param context the application
   * @return a description of everything that does not match, or an empty list
   */
  public List<String> problems(ApplicationContext context) {
    return new ManifestCheck(this, context).problems();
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
    return Stream.of("bot_events", "user_events")
        .flatMap(list -> elements(SETTINGS, "event_subscriptions", list))
        .map(JsonElement::getAsString)
        .collect(Collectors.toSet());
  }

  /** The functions by callback ID. */
  Map<String, ManifestFunction> functions() {
    var version =
        object("_metadata").flatMap(metadata -> text(metadata, "major_version")).orElse("1");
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
                                    id, function.getAsJsonObject(), "1".equals(version)))));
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
