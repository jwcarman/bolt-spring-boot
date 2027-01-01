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
import java.util.List;
import java.util.Properties;

import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.util.StringUtils;

/** The scopes that Slack documents. */
final class SlackScopes {

  private static final Properties EVENTS = load("event-scopes.properties");

  private SlackScopes() {}

  /** The scopes of which an event needs one. Empty if it needs none, or is not known. */
  static List<String> ofEvent(String event) {
    return List.of(StringUtils.commaDelimitedListToStringArray(EVENTS.getProperty(event, "")));
  }

  static Properties load(String file) {
    try {
      return PropertiesLoaderUtils.loadProperties(new ClassPathResource(file, SlackScopes.class));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
