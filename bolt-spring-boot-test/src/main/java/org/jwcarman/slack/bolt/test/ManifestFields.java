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

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.springframework.util.StringUtils;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/** The fields of a manifest that Slack requires, and those that nobody has filled in yet. */
final class ManifestFields {

  /** What {@link ManifestStarter} writes. */
  private static final Pattern TODO = Pattern.compile("(https://)?TODO([:/].*)?");

  private static final String DESCRIPTION = "description";

  private record Field(String path, String name, JsonElement value) {

    private Stream<Field> withAllBelow() {
      var below =
          switch (value) {
            case JsonObject object ->
                object.entrySet().stream()
                    .map(
                        entry ->
                            new Field(
                                path + "." + entry.getKey(), entry.getKey(), entry.getValue()));
            case JsonElement array when array.isJsonArray() ->
                IntStream.range(0, array.getAsJsonArray().size())
                    .mapToObj(
                        i -> new Field(path + "[" + i + "]", "", array.getAsJsonArray().get(i)));
            default -> Stream.<Field>empty();
          };
      return Stream.concat(Stream.of(this), below.flatMap(Field::withAllBelow));
    }

    private boolean isTodo() {
      return ManifestFields.isTodo(name)
          || value.isJsonPrimitive() && ManifestFields.isTodo(value.getAsString());
    }

    private Stream<String> missing(List<String> names) {
      var object = SlackManifest.asObject(value).orElseGet(JsonObject::new);
      return names.stream()
          .filter(name -> !StringUtils.hasText(SlackManifest.text(object, name).orElse("")))
          .map(name -> path + "." + name + " is missing");
    }
  }

  private ManifestFields() {}

  private static boolean isTodo(String value) {
    return TODO.matcher(value).matches();
  }

  /** The paths of everything that still has a placeholder. */
  static List<String> todos(JsonObject manifest) {
    return new Field("", "", manifest)
        .withAllBelow()
        .filter(Field::isTodo)
        .map(field -> field.path().substring(1))
        .toList();
  }

  /** What is missing of the fields that Slack requires. */
  static List<String> missing(JsonObject manifest) {
    return Stream.of(
            new Field("display_information", "", manifest.get("display_information"))
                .missing(List.of("name")),
            matching(manifest, "features\\.bot_user")
                .flatMap(f -> f.missing(List.of("display_name"))),
            matching(manifest, "features\\.slash_commands\\[\\d+]")
                .flatMap(f -> f.missing(List.of("command", DESCRIPTION))),
            matching(manifest, "features\\.shortcuts\\[\\d+]")
                .flatMap(f -> f.missing(List.of("name", "type", "callback_id", DESCRIPTION))),
            functions(manifest).flatMap(f -> f.missing(List.of("title", DESCRIPTION))))
        .flatMap(missing -> missing)
        .toList();
  }

  private static Stream<Field> functions(JsonObject manifest) {
    return SlackManifest.asObject(manifest.get("functions")).map(JsonObject::asMap).stream()
        .map(Map::entrySet)
        .flatMap(Collection::stream)
        .map(entry -> new Field("functions." + entry.getKey(), "", entry.getValue()));
  }

  private static Stream<Field> matching(JsonObject manifest, String path) {
    return new Field("", "", manifest)
        .withAllBelow()
        .filter(field -> field.path().matches("\\." + path))
        .map(field -> new Field(field.path().substring(1), "", field.value()));
  }
}
