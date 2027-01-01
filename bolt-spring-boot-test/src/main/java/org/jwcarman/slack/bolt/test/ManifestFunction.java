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

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * A workflow function in a manifest.
 *
 * @param id the callback ID
 * @param json what the manifest says about it
 * @param firstVersion whether the manifest is of version 1, which has each parameter directly in
 *     {@code input_parameters}. Later ones have them in {@code properties}.
 */
record ManifestFunction(String id, JsonObject json, boolean firstVersion) {

  static final String INPUTS = "input_parameters";
  static final String OUTPUTS = "output_parameters";

  /** What keeps Slack from accepting the function's parameters. */
  Stream<String> problems() {
    return Stream.of(INPUTS, OUTPUTS).flatMap(key -> problem(key).stream());
  }

  private Optional<String> problem(String key) {
    var parameters = SlackManifest.asObject(json.get(key));
    if (parameters.isEmpty()) {
      return Optional.of("functions.%s needs %s".formatted(id, key));
    }
    if (firstVersion == properties(parameters.get()).isEmpty()) {
      return Optional.empty();
    }
    return Optional.of(
        firstVersion
            ? "functions.%s.%s has properties, which needs _metadata.major_version 2"
                .formatted(id, key)
            : "functions.%s.%s has to have its parameters in properties, as the manifest is of version 2"
                .formatted(id, key));
  }

  /** The names of the inputs or outputs, in either version's format. */
  Set<String> names(String key) {
    return parameters(key).keySet();
  }

  /** The names of the outputs that Slack does not accept the function's success without. */
  Set<String> requiredOutputs() {
    var listed =
        SlackManifest.asObject(json.get(OUTPUTS)).map(outputs -> outputs.get("required")).stream()
            .filter(JsonElement::isJsonArray)
            .flatMap(required -> required.getAsJsonArray().asList().stream())
            .map(JsonElement::getAsString);
    var marked =
        parameters(OUTPUTS).entrySet().stream()
            .filter(
                output ->
                    SlackManifest.asObject(output.getValue())
                        .flatMap(parameter -> SlackManifest.text(parameter, "is_required"))
                        .filter("true"::equals)
                        .isPresent())
            .map(Map.Entry::getKey);
    return Stream.concat(listed, marked).collect(Collectors.toSet());
  }

  private Map<String, JsonElement> parameters(String key) {
    return SlackManifest.asObject(json.get(key))
        .map(parameters -> properties(parameters).orElse(parameters))
        .map(JsonObject::asMap)
        .orElse(Map.of());
  }

  /** In version 1, a parameter can have the name {@code properties}. That one has a type. */
  private static Optional<JsonObject> properties(JsonObject parameters) {
    return SlackManifest.asObject(parameters.get("properties"))
        .filter(properties -> SlackManifest.text(properties, "type").isEmpty());
  }
}
