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

import org.jwcarman.slack.bolt.autoconfigure.SlackAppCustomizer;
import org.jwcarman.slack.bolt.autoconfigure.SlackProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;

import com.slack.api.bolt.App;

/** The beans of {@link AutoConfigureMockSlack}. */
@Configuration(proxyBeanMethods = false)
class MockSlackConfiguration {

  @Bean
  MockSlack mockSlack() throws IOException {
    return new MockSlack();
  }

  /** Comes first, so that the application's own customizers call the mock too. */
  @Bean
  @Order(Ordered.HIGHEST_PRECEDENCE)
  SlackAppCustomizer mockSlackCustomizer(MockSlack slack) {
    return app -> app.config().getSlack().getConfig().setMethodsEndpointUrlPrefix(slack.url());
  }

  @Bean
  SlackSender slackSender(
      App app, SlackProperties properties, Environment environment, MockSlack slack) {
    return new SlackSender(
        new SlackEndpoint(app, properties.eventsPath(), environment), slack.responseUrl());
  }
}
