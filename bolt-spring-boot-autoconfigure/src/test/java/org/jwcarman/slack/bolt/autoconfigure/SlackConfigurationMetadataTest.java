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
package org.jwcarman.slack.bolt.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.reflect.Parameter;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.ClassUtils;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** The metadata is written by hand, so this keeps it in step with the records it describes. */
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class SlackConfigurationMetadataTest {

  private static Map<String, JsonObject> listed(boolean deprecated) throws IOException {
    try (var in =
        SlackProperties.class
            .getClassLoader()
            .getResourceAsStream("META-INF/spring-configuration-metadata.json")) {
      assertThat(in).as("the configuration metadata resource").isNotNull();
      var root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8));
      Map<String, JsonObject> byName = new HashMap<>();
      for (var element : root.getAsJsonObject().getAsJsonArray("properties")) {
        var property = element.getAsJsonObject();
        if (property.has("deprecation") == deprecated) {
          byName.put(property.get("name").getAsString(), property);
        }
      }
      return byName;
    }
  }

  private static Map<String, Parameter> bound() {
    Map<String, Parameter> byName = new HashMap<>();
    Stream.of(SlackProperties.class)
        .forEach(
            type -> add(type.getAnnotation(ConfigurationProperties.class).value(), type, byName));
    return byName;
  }

  private static void add(String prefix, Class<?> type, Map<String, Parameter> byName) {
    for (var parameter : type.getDeclaredConstructors()[0].getParameters()) {
      var name = prefix + "." + kebab(parameter.getName());
      if (parameter.getType().isRecord()) {
        add(name, parameter.getType(), byName);
      } else {
        byName.put(name, parameter);
      }
    }
  }

  private static String kebab(String name) {
    return name.replaceAll("([a-z])([A-Z])", "$1-$2").toLowerCase(Locale.ROOT);
  }

  @Test
  void every_property_is_listed_and_nothing_else() throws Exception {
    assertThat(listed(false)).containsOnlyKeys(bound().keySet());
  }

  @Test
  void every_property_has_its_type_a_description_and_its_default() throws Exception {
    var bound = bound();
    listed(false)
        .forEach(
            (name, property) -> {
              var parameter = bound.get(name);
              assertThat(property.get("type").getAsString())
                  .as(name)
                  .isEqualTo(ClassUtils.resolvePrimitiveIfNecessary(parameter.getType()).getName());
              assertThat(property.get("description").getAsString()).as(name).isNotBlank();
              assertThat(
                      property.has("defaultValue")
                          ? property.get("defaultValue").getAsString()
                          : null)
                  .as(name)
                  .isEqualTo(defaultOf(parameter));
            });
  }

  private static String defaultOf(Parameter parameter) {
    return Optional.ofNullable(parameter.getAnnotation(DefaultValue.class))
        .flatMap(value -> Arrays.stream(value.value()).findFirst())
        .orElse(null);
  }

  @Test
  void every_renamed_property_names_the_one_that_replaced_it() throws Exception {
    assertThat(listed(true).values())
        .hasSize(6)
        .allSatisfy(
            property ->
                assertThat(bound())
                    .containsKey(
                        property.getAsJsonObject("deprecation").get("replacement").getAsString()));
  }
}
