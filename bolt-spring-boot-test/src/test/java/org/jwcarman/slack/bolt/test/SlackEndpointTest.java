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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.UncheckedIOException;
import java.util.ArrayList;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import com.slack.api.bolt.App;
import com.slack.api.bolt.AppConfig;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class SlackEndpointTest {

  private final MockEnvironment environment = new MockEnvironment();
  private final SlackEndpoint endpoint =
      new SlackEndpoint(
          new App(AppConfig.builder().signingSecret("secret").build(), new ArrayList<>()),
          "/slack/events",
          environment);

  @Test
  void says_how_to_start_a_server_when_there_is_none() {
    assertThatThrownBy(() -> endpoint.post("application/json", "{}"))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("RANDOM_PORT");
  }

  @Test
  void fails_when_the_application_does_not_answer() throws Exception {
    try (var closed = new MockSlack()) {
      environment.setProperty("local.server.port", closed.url().replaceAll("\\D", ""));
    }

    assertThatThrownBy(() -> endpoint.post("application/json", "{}"))
        .isInstanceOf(UncheckedIOException.class);
  }

  @Test
  void stays_interrupted() {
    environment.setProperty("local.server.port", "1");
    Thread.currentThread().interrupt();

    assertThatThrownBy(() -> endpoint.post("application/json", "{}"))
        .isInstanceOf(IllegalStateException.class)
        .hasCauseInstanceOf(InterruptedException.class);
    assertThat(Thread.interrupted()).isTrue();
  }
}
