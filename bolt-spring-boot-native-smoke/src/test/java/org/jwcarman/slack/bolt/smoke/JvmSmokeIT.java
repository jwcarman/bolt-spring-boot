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

import org.jwcarman.slack.bolt.test.AutoConfigureMockSlack;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.TestPropertySource;

/** Keeps the scenarios right in every build, without a native image. */
@AutoConfigureMockSlack
@SpringBootTest(
    webEnvironment = WebEnvironment.RANDOM_PORT,
    properties = "BULLA_LOCAL_KEY=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=")
class JvmSmokeIT extends SmokeScenarios {

  /** The same application, connected to the mock. It still listens for installations. */
  @TestPropertySource(properties = "slack.app-token=xapp-smoke")
  static class SocketModeIT extends JvmSmokeIT {}

  @LocalServerPort private int port;

  @Override
  protected int port() {
    return port;
  }

  @Override
  protected String slackUrl() {
    return slack.url();
  }
}
