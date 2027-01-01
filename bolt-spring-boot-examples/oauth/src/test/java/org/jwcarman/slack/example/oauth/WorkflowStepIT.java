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

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.jwcarman.slack.bolt.annotation.Function;
import org.jwcarman.slack.bolt.annotation.SlackController;
import org.jwcarman.slack.bolt.test.AutoConfigureMockSlack;
import org.jwcarman.slack.bolt.test.MockSlack;
import org.jwcarman.slack.bolt.test.SlackSender;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.context.annotation.Import;

import com.slack.api.bolt.model.builtin.DefaultInstaller;
import com.slack.api.bolt.service.InstallationService;

/** The example has no workflow steps, but an application with OAuth can. */
@AutoConfigureMockSlack
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
@SpringBootTest(
    webEnvironment = WebEnvironment.RANDOM_PORT,
    properties = {
      "SLACK_SIGNING_SECRET=my-signing-secret",
      "SLACK_CLIENT_ID=my-client-id",
      "SLACK_CLIENT_SECRET=my-client-secret",
      "BULLA_LOCAL_KEY=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=",
      "spring.datasource.url=jdbc:h2:mem:steps"
    })
@Import(WorkflowStepIT.Steps.class)
class WorkflowStepIT {

  @SlackController
  @TestComponent
  static class Steps {
    @Function("count")
    Map<String, Object> count(String text) {
      return Map.of("length", text.length());
    }
  }

  @Autowired private SlackSender sender;
  @Autowired private MockSlack slack;
  @Autowired private InstallationService installations;

  @Test
  void a_workflow_step_finds_the_organization_wide_installation() throws Exception {
    var installer = new DefaultInstaller();
    installer.setEnterpriseId("E2");
    installer.setIsEnterpriseInstall(true);
    installer.setInstallerUserId("U1");
    installer.setBotAccessToken("xoxb-E2");
    installations.saveInstallerAndBot(installer);

    var reply = sender.inEnterprise("E2").runFunction("count", "{\"text\": \"abc\"}", "length");

    assertThat(reply.status()).isEqualTo(200);
    assertThat(slack.awaitCall("functions.completeSuccess").parameter("outputs"))
        .isEqualTo("{\"length\":3}");
  }
}
