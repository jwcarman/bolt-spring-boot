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

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.jwcarman.bulla.autoconfigure.BullaAutoConfiguration;
import org.jwcarman.slack.bolt.jdbc.JdbcInstallationService;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;

import com.slack.api.bolt.App;
import com.slack.api.bolt.AppConfig;
import com.slack.api.bolt.service.InstallationService;
import com.slack.api.bolt.service.builtin.FileInstallationService;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class JdbcInstallationAutoConfigurationTest {

  private static final String[] KEY = {
    "bulla.keys.main.alg=LOCAL-HKDF-SHA256",
    "bulla.keys.main.kid=main",
    "bulla.keys.main.secret=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE="
  };

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner()
          .withConfiguration(
              AutoConfigurations.of(
                  BullaAutoConfiguration.class,
                  SlackAutoConfiguration.class,
                  JdbcInstallationAutoConfiguration.class,
                  DataSourceAutoConfiguration.class))
          .withPropertyValues("slack.signing-secret=secret");

  private final ApplicationContextRunner oauth =
      runner.withPropertyValues("slack.client-id=id", "slack.client-secret=client-secret");

  static class OwnStore {
    @Bean
    InstallationService files() {
      return new FileInstallationService(new AppConfig());
    }
  }

  @Test
  void stores_installations_in_OAuth_mode() {
    oauth
        .withPropertyValues(KEY)
        .run(
            context ->
                assertThat(context)
                    .hasSingleBean(App.class)
                    .getBean(InstallationService.class)
                    .isInstanceOf(JdbcInstallationService.class));
  }

  @Test
  void does_not_start_without_an_encryption_key() {
    oauth.run(
        context ->
            assertThat(context)
                .getFailure()
                .rootCause()
                .hasMessageContaining("no key is configured"));
  }

  @Test
  void does_nothing_in_single_team_mode() {
    runner
        .withPropertyValues(KEY)
        .withPropertyValues("slack.bot-token=xoxb-test")
        .run(
            context ->
                assertThat(context).hasNotFailed().doesNotHaveBean(InstallationService.class));
  }

  @Test
  void does_nothing_when_a_bot_token_overrides_the_OAuth_credentials() {
    oauth
        .withPropertyValues(KEY)
        .withPropertyValues("slack.bot-token=xoxb-test")
        .run(
            context ->
                assertThat(context).hasNotFailed().doesNotHaveBean(InstallationService.class));
  }

  @Test
  void leaves_the_application_its_own_store() {
    oauth
        .withPropertyValues(KEY)
        .withUserConfiguration(OwnStore.class)
        .run(
            context ->
                assertThat(context)
                    .hasNotFailed()
                    .getBean(InstallationService.class)
                    .isInstanceOf(FileInstallationService.class));
  }

  @Test
  void does_nothing_without_the_JDBC_module() {
    oauth
        .withPropertyValues(KEY)
        .withClassLoader(new FilteredClassLoader(JdbcInstallationService.class))
        .run(
            context ->
                assertThat(context)
                    .hasNotFailed()
                    .hasSingleBean(App.class)
                    .doesNotHaveBean(InstallationService.class));
  }
}
