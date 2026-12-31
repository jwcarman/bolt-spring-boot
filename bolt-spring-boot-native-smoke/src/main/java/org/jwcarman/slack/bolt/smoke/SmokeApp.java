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

import org.jwcarman.slack.bolt.core.SlackAppCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.util.StringUtils;

/** An application in OAuth mode that keeps its installations in a database. */
@SpringBootApplication
public class SmokeApp {

  public static void main(String[] args) {
    SpringApplication.run(SmokeApp.class, args);
  }

  @Bean
  SlackAppCustomizer tokenRevocation() {
    return app -> app.enableTokenRevocationHandlers();
  }

  /**
   * Sends the calls to Slack to a mock outside this process. This is no condition on the bean,
   * because a native image decides those while it is built.
   */
  @Bean
  SlackAppCustomizer slackUrl(@Value("${smoke.slack-url:}") String url) {
    return app -> {
      if (StringUtils.hasText(url)) {
        app.slack().getConfig().setMethodsEndpointUrlPrefix(url);
      }
    };
  }
}
