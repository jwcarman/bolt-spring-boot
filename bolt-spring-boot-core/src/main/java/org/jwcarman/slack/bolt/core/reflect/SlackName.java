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
package org.jwcarman.slack.bolt.core.reflect;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * A name in Java and the IDs in Slack that it can stand for: as written, in kebab case, in snake
 * case, or ignoring case.
 *
 * @param value the name as written
 * @param spellings the IDs to look for, the best first
 * @param ignoresCase whether an ID that only differs in case will do if there is none of these
 */
public record SlackName(String value, List<String> spellings, boolean ignoresCase) {

  /**
   * Works out the spellings of a name.
   *
   * @param value the name as written in Java
   * @return the name
   */
  public static SlackName of(String value) {
    return new SlackName(value, List.of(value, separated(value, "-"), separated(value, "_")), true);
  }

  /**
   * A name that stands for one ID only, such as the value of an annotation.
   *
   * @param id the ID
   * @return the name
   */
  public static SlackName exactly(String id) {
    return new SlackName(id, List.of(id), false);
  }

  private static String separated(String name, String separator) {
    return name.replaceAll("([a-z])([A-Z])", "$1" + separator + "$2").toLowerCase(Locale.ROOT);
  }

  /**
   * Finds the ID that the name stands for.
   *
   * @param ids the IDs there are
   * @return the best match, or nothing
   */
  public Optional<String> findIn(Set<String> ids) {
    return spellings.stream()
        .filter(ids::contains)
        .findFirst()
        .or(() -> ids.stream().filter(id -> ignoresCase && value.equalsIgnoreCase(id)).findFirst());
  }

  @Override
  public String toString() {
    return value;
  }
}
