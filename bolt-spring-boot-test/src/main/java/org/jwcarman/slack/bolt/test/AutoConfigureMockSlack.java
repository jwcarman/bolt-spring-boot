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

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.context.annotation.Import;

/**
 * Put this on a {@code @SpringBootTest} class to test the application through Bolt without Slack.
 * It adds two beans to inject:
 *
 * <ul>
 *   <li>{@link SlackSender} sends the application signed requests, as Slack does. Over HTTP the
 *       test needs a running server, so {@code webEnvironment = WebEnvironment.RANDOM_PORT}. In
 *       Socket Mode, with any {@code slack.app-token}, it needs none.
 *   <li>{@link MockSlack} receives the calls the application makes to Slack's Web API. It forgets
 *       them before each test.
 * </ul>
 */
@Documented
@Inherited
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Import(MockSlackConfiguration.class)
public @interface AutoConfigureMockSlack {

  /**
   * The app's manifest as JSON, such as {@code manifest.json}, to check its scopes. A test then
   * fails if the application calls a method of the Web API without a scope for it, which Slack
   * answers with {@code missing_scope}.
   *
   * @return the file, from the directory of the module under test. Empty to check nothing.
   */
  String manifest() default "";
}
