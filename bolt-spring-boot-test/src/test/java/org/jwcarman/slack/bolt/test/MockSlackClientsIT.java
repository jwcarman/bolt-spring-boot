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

import java.util.List;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.annotation.Bean;

import com.slack.api.bolt.App;
import com.slack.api.bolt.AppConfig;
import com.slack.api.methods.MethodsClient;

/** A client that a bean takes from the {@link App} at startup must not call the real Slack. */
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class MockSlackClientsIT {

  @EnableAutoConfiguration
  static class ClientFromTheApp {
    @Bean
    MethodsClient client(App app) {
      return app.client();
    }
  }

  @EnableAutoConfiguration
  static class ClientFromAnAppOfItsOwn {
    @Bean
    App app() {
      return new App(
          AppConfig.builder().signingSecret("secret").singleTeamBotToken("xoxb-own").build(),
          List.of());
    }

    @Bean
    MethodsClient client(App app) {
      return app.client();
    }
  }

  @EnableAutoConfiguration
  static class ClientFromTheConfiguration {
    @Bean
    MethodsClient client(AppConfig config) {
      return config.getSlack().methods("xoxb-test");
    }
  }

  @Nested
  @AutoConfigureMockSlack
  @SpringBootTest(
      classes = ClientFromTheApp.class,
      webEnvironment = WebEnvironment.RANDOM_PORT,
      properties = {"slack.signing-secret=secret", "slack.bot-token=xoxb-test"})
  class Taken_from_the_app {
    @Test
    void calls_the_mock(@Autowired MethodsClient client, @Autowired MockSlack slack) {
      assertThat(client.getEndpointUrlPrefix()).isEqualTo(slack.url());
    }
  }

  @Nested
  @AutoConfigureMockSlack
  @SpringBootTest(
      classes = ClientFromAnAppOfItsOwn.class,
      webEnvironment = WebEnvironment.RANDOM_PORT,
      properties = {"slack.signing-secret=secret", "slack.bot-token=xoxb-test"})
  class Taken_from_an_app_of_its_own {
    @Test
    void calls_the_mock(@Autowired MethodsClient client, @Autowired MockSlack slack) {
      assertThat(client.getEndpointUrlPrefix()).isEqualTo(slack.url());
    }
  }

  @Nested
  @AutoConfigureMockSlack
  @SpringBootTest(
      classes = ClientFromTheConfiguration.class,
      webEnvironment = WebEnvironment.RANDOM_PORT,
      properties = {"slack.signing-secret=secret", "slack.bot-token=xoxb-test"})
  class Taken_from_the_configuration {
    @Test
    void calls_the_mock(@Autowired MethodsClient client, @Autowired MockSlack slack) {
      assertThat(client.getEndpointUrlPrefix()).isEqualTo(slack.url());
    }
  }
}
