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

import java.beans.BeanInfo;
import java.beans.Introspector;
import java.beans.PropertyDescriptor;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** The metadata is written by hand, so this keeps it in step with {@link SlackProperties}. */
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class SlackConfigurationMetadataTest {

  private static Map<String, JsonObject> listed() throws IOException {
    try (var in =
        SlackProperties.class
            .getClassLoader()
            .getResourceAsStream("META-INF/spring-configuration-metadata.json")) {
      assertThat(in).as("the configuration metadata resource").isNotNull();
      Map<String, JsonObject> byName = new HashMap<>();
      var root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8));
      for (var element : root.getAsJsonObject().getAsJsonArray("properties")) {
        var property = element.getAsJsonObject();
        byName.put(property.get("name").getAsString(), property);
      }
      return byName;
    }
  }

  private static Map<String, PropertyDescriptor> bound() throws Exception {
    BeanInfo info = Introspector.getBeanInfo(SlackProperties.class, Object.class);
    Map<String, PropertyDescriptor> byName = new HashMap<>();
    for (PropertyDescriptor property : info.getPropertyDescriptors()) {
      byName.put("slack." + kebab(property.getName()), property);
    }
    return byName;
  }

  private static String kebab(String name) {
    return name.replaceAll("([a-z])([A-Z])", "$1-$2").toLowerCase(Locale.ROOT);
  }

  @Test
  void every_property_is_listed_and_nothing_else() throws Exception {
    assertThat(listed()).containsOnlyKeys(bound().keySet());
  }

  @Test
  void every_property_has_its_type_and_a_description() throws Exception {
    var bound = bound();
    listed()
        .forEach(
            (name, property) -> {
              assertThat(property.get("type").getAsString())
                  .as(name)
                  .isEqualTo(bound.get(name).getPropertyType().getName());
              assertThat(property.get("description").getAsString()).as(name).isNotBlank();
            });
  }

  @Test
  void the_listed_defaults_are_the_real_defaults() throws Exception {
    var defaults = new SlackProperties();
    var listed = listed();
    for (var entry : bound().entrySet()) {
      var actual = entry.getValue().getReadMethod().invoke(defaults);
      var documented = listed.get(entry.getKey()).get("defaultValue");
      assertThat(documented == null ? null : documented.getAsString())
          .as(entry.getKey())
          .isEqualTo(actual);
    }
  }
}
