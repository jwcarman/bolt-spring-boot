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

import org.jwcarman.slack.bolt.autoconfigure.SlackProperties;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import com.slack.api.Slack;
import com.slack.api.bolt.App;
import com.slack.api.bolt.AppConfig;

/** The beans of {@link AutoConfigureMockSlack}. */
@Configuration(proxyBeanMethods = false)
class MockSlackConfiguration {

  @Bean
  MockSlack mockSlack() throws IOException {
    return new MockSlack();
  }

  /**
   * Points Bolt at the mock before any other bean gets the {@link App} or its configuration. A
   * client keeps the URL it was created with, so later would be too late for one that a bean takes
   * at startup.
   */
  @Bean
  static BeanPostProcessor mockSlackPostProcessor(ObjectProvider<MockSlack> slack) {
    return new BeanPostProcessor() {
      @Override
      public Object postProcessAfterInitialization(Object bean, String beanName) {
        switch (bean) {
          case App app -> callMock(app.slack());
          case AppConfig config -> callMock(config.getSlack());
          default -> {
            // Nothing else calls Slack through Bolt.
          }
        }
        return bean;
      }

      private void callMock(Slack client) {
        client.getConfig().setMethodsEndpointUrlPrefix(slack.getObject().url());
      }
    };
  }

  @Bean
  SlackSender slackSender(
      App app, SlackProperties properties, Environment environment, MockSlack slack) {
    return new SlackSender(
        slack.transport(new SlackEndpoint(app, properties.eventsPath(), environment)),
        slack.responseUrl());
  }
}
