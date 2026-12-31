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
package org.jwcarman.slack.bolt.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a method as a Slack slash command handler. The annotated method is registered with {@link
 * com.slack.api.bolt.App#command(String, com.slack.api.bolt.handler.builtin.SlashCommandHandler)}.
 *
 * <p>The method may take a {@code SlashCommandRequest}, a {@code SlashCommandContext} and
 * parameters annotated from the {@code bind} package, in any order, and return {@code void}, a
 * {@code String}, a {@code Response} or an object to send as JSON.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface SlashCommand {
  /**
   * The slash command to handle (e.g., {@code "/deploy"}).
   *
   * <p>{@code ${...}} property placeholders are resolved.
   *
   * @return the slash command pattern
   */
  String value();
}
