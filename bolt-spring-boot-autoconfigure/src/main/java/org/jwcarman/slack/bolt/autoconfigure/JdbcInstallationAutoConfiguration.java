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
package org.jwcarman.slack.bolt.autoconfigure;

import javax.sql.DataSource;

import org.jwcarman.bulla.Bulla;
import org.jwcarman.slack.bolt.jdbc.JdbcInstallationService;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnSingleCandidate;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;

import com.slack.api.bolt.service.InstallationService;

/**
 * Keeps the installations of an app in OAuth mode in the application's database, when {@code
 * bolt-spring-boot-jdbc} is on the class path and the application has no {@link
 * InstallationService} of its own.
 */
@AutoConfiguration(
    before = SlackAutoConfiguration.class,
    afterName = "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration")
@ConditionalOnClass(JdbcInstallationService.class)
@ConditionalOnProperty(prefix = "slack", name = "signing-secret")
@Conditional(SlackAutoConfiguration.OnOAuthMode.class)
@ConditionalOnSingleCandidate(DataSource.class)
@ConditionalOnMissingBean(InstallationService.class)
@EnableConfigurationProperties(SlackProperties.class)
public class JdbcInstallationAutoConfiguration {

  /**
   * Creates the store.
   *
   * @param dataSource the application's database
   * @param properties the Slack properties
   * @param bulla encrypts the installations
   * @return the store
   */
  @Bean
  public JdbcInstallationService slackInstallationService(
      DataSource dataSource, SlackProperties properties, Bulla bulla) {
    return new JdbcInstallationService(dataSource, properties.clientId(), bulla);
  }
}
