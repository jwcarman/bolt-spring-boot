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
package org.jwcarman.slack.example.oauth;

import org.jwcarman.slack.bolt.annotation.SlackController;
import org.jwcarman.slack.bolt.annotation.SlashCommand;
import org.jwcarman.slack.bolt.annotation.bind.UserId;

import com.slack.api.bolt.context.builtin.SlashCommandContext;

/** Handlers look the same as in an app for one workspace. */
@SlackController
public class GreetingHandlers {

  /** The context belongs to the workspace that sent the command, and so does its token. */
  @SlashCommand("/hello-oauth")
  public String hello(@UserId String userId, SlashCommandContext context) {
    return "Hello, <@%s>! Your workspace is %s.".formatted(userId, context.getTeamId());
  }
}
