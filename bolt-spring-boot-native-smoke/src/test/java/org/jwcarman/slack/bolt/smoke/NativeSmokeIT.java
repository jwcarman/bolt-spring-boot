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
package org.jwcarman.slack.bolt.smoke;

import java.net.URI;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestInstance.Lifecycle;
import org.jwcarman.slack.bolt.autoconfigure.SlackAutoConfiguration;
import org.jwcarman.slack.bolt.test.AutoConfigureMockSlack;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.Testcontainers;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;

/**
 * The same scenarios against the native image, in a container. The context of this test is not the
 * application: it only holds the mock and the sender, which signs with the same secret.
 */
@AutoConfigureMockSlack
@TestInstance(Lifecycle.PER_CLASS)
@SpringBootTest(classes = NativeSmokeIT.Slack.class, webEnvironment = WebEnvironment.NONE)
class NativeSmokeIT extends SmokeScenarios {

  /** The same image, which the app token alone switches to Socket Mode. */
  static class SocketModeIT extends NativeSmokeIT {
    @Override
    String appToken() {
      return "xapp-smoke";
    }
  }

  private static final int HTTP = 8080;

  private static final GenericContainer<?> APP =
      new GenericContainer<>(System.getProperty("smoke.image"))
          .withEnv("BULLA_LOCAL_KEY", "MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=")
          .withExposedPorts(HTTP)
          .waitingFor(Wait.forHttp("/slack/install"));

  @ImportAutoConfiguration(SlackAutoConfiguration.class)
  static class Slack {}

  /** Where the sender sends its requests. It asks for the port each time. */
  @DynamicPropertySource
  static void port(DynamicPropertyRegistry properties) {
    properties.add("local.server.port", () -> APP.getMappedPort(HTTP));
  }

  /** Blank for HTTP. */
  String appToken() {
    return "";
  }

  @BeforeAll
  void start_the_image() {
    Testcontainers.exposeHostPorts(
        URI.create(slack.url()).getPort(), URI.create(slack.webSocketUrl()).getPort());
    APP.withEnv("SMOKE_SLACK_URL", slackUrl()).withEnv("SLACK_APP_TOKEN", appToken()).start();
  }

  @AfterAll
  void stop_the_image() {
    APP.stop();
  }

  @Override
  protected int port() {
    return APP.getMappedPort(HTTP);
  }

  @Override
  protected String slackUrl() {
    return slack.url().replace("localhost", GenericContainer.INTERNAL_HOST_HOSTNAME);
  }
}
