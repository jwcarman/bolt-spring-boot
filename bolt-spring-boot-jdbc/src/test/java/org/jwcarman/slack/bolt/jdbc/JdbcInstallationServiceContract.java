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
package org.jwcarman.slack.bolt.jdbc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.IntFunction;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.jwcarman.bulla.Bulla;
import org.jwcarman.bulla.config.KeyConfig;
import org.jwcarman.bulla.error.RefusedException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.slack.api.bolt.model.Installer;
import com.slack.api.bolt.model.builtin.DefaultInstaller;

/** What the store does in every database. */
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
abstract class JdbcInstallationServiceContract {

  private static final int THREADS = 8;

  private static final KeyConfig OLD_KEY =
      KeyConfig.local("old", "old", "MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=");
  private static final KeyConfig NEW_KEY =
      KeyConfig.local("new", "new", "QUJDREVGR0hJSktMTU5PUFFSU1RVVldYWVowMTIzNDU=");

  final Bulla bulla = Bulla.builder().key(OLD_KEY).build();

  private DataSource dataSource;
  private JdbcTemplate jdbc;
  private JdbcInstallationService service;

  abstract DataSource dataSource();

  @BeforeEach
  void start_with_empty_tables() {
    dataSource = dataSource();
    jdbc = new JdbcTemplate(dataSource);
    jdbc.update("DELETE FROM slack_bot");
    jdbc.update("DELETE FROM slack_installer");
    service = service("client");
  }

  private JdbcInstallationService service(String clientId) {
    return new JdbcInstallationService(dataSource, clientId, bulla);
  }

  static DefaultInstaller installer(String enterprise, String team, String user) {
    var installer = new DefaultInstaller();
    installer.setEnterpriseId(enterprise);
    installer.setTeamId(team);
    installer.setInstallerUserId(user);
    installer.setInstallerUserAccessToken("xoxp-" + user);
    installer.setBotAccessToken("xoxb-" + team);
    installer.setBotScope("commands");
    return installer;
  }

  @Nested
  class An_installation {

    @Test
    void is_found_by_workspace_and_user() {
      service.saveInstallerAndBot(installer(null, "T1", "U1"));

      assertThat(service.findBot(null, "T1").getBotAccessToken()).isEqualTo("xoxb-T1");
      assertThat(service.findInstaller(null, "T1", "U1").getInstallerUserAccessToken())
          .isEqualTo("xoxp-U1");
    }

    @Test
    void is_null_when_there_is_none() {
      assertThat(service.findBot(null, "T1")).isNull();
      assertThat(service.findBot(null, null)).isNull();
      assertThat(service.findInstaller("E1", "T1", "U1")).isNull();
    }

    @Test
    void replaces_the_earlier_one() {
      service.saveInstallerAndBot(installer(null, "T1", "U1"));
      var again = installer(null, "T1", "U1");
      again.setBotAccessToken("xoxb-new");

      service.saveInstallerAndBot(again);

      assertThat(service.findBot(null, "T1").getBotAccessToken()).isEqualTo("xoxb-new");
    }

    @Test
    void keeps_the_bot_when_a_user_installs_without_bot_scopes() {
      service.saveInstallerAndBot(installer(null, "T1", "U1"));
      var userOnly = installer(null, "T1", "U2");
      userOnly.setBotAccessToken(null);

      service.saveInstallerAndBot(userOnly);

      assertThat(service.findBot(null, "T1").getBotAccessToken()).isEqualTo("xoxb-T1");
      assertThat(service.findInstaller(null, "T1", "U2")).isNotNull();
    }

    @Test
    void belongs_to_one_app() {
      service.saveInstallerAndBot(installer(null, "T1", "U1"));

      assertThat(service("other").findBot(null, "T1")).isNull();
    }

    @Test
    void is_not_readable_in_the_database() {
      service.saveInstallerAndBot(installer(null, "T1", "U1"));

      var rows = jdbc.queryForList("SELECT data FROM slack_bot", String.class);
      rows.addAll(jdbc.queryForList("SELECT data FROM slack_installer", String.class));
      // Whole tokens: the ciphertext is random, so it has any few letters now and then
      assertThat(rows)
          .hasSize(2)
          .noneMatch(row -> row.contains("xoxb-T1") || row.contains("xoxp-U1"));
    }

    @Test
    void does_not_open_in_the_row_of_another_workspace() {
      service.saveInstallerAndBot(installer(null, "T1", "U1"));
      service.saveInstallerAndBot(installer(null, "T2", "U1"));
      var data =
          jdbc.queryForObject("SELECT data FROM slack_bot WHERE team_id = 'T1'", String.class);
      jdbc.update("UPDATE slack_bot SET data = ? WHERE team_id = 'T2'", data);

      assertThatThrownBy(() -> service.findBot(null, "T2")).isInstanceOf(RefusedException.class);
    }

    @Test
    void moves_to_a_new_key_when_it_is_saved_again() {
      service.saveInstallerAndBot(installer(null, "T1", "U1"));
      var both = Bulla.builder().key(OLD_KEY).key(NEW_KEY).sealKeys("new").build();
      var rotated = new JdbcInstallationService(dataSource, "client", both);

      var bot = rotated.findBot(null, "T1");
      assertThat(bot.getBotAccessToken()).isEqualTo("xoxb-T1");
      rotated.saveBot(bot);

      var newOnly =
          new JdbcInstallationService(dataSource, "client", Bulla.builder().key(NEW_KEY).build());
      assertThat(newOnly.findBot(null, "T1").getBotAccessToken()).isEqualTo("xoxb-T1");
      assertThatThrownBy(() -> newOnly.findInstaller(null, "T1", "U1"))
          .isInstanceOf(RefusedException.class);
    }

    @Test
    void can_be_long() {
      var installer = installer(null, "T1", "U1");
      installer.setBotScope("chat:write,".repeat(2000));

      service.saveInstallerAndBot(installer);

      assertThat(service.findInstaller(null, "T1", "U1").getBotScope())
          .isEqualTo(installer.getBotScope());
    }

    @Test
    void has_no_history() {
      assertThat(service.isHistoricalDataEnabled()).isFalse();
      assertThatNoException().isThrownBy(() -> service.setHistoricalDataEnabled(false));
      assertThatThrownBy(() -> service.setHistoricalDataEnabled(true))
          .isInstanceOf(UnsupportedOperationException.class);
    }
  }

  @Nested
  class In_an_organization {

    @Test
    void the_organization_wide_bot_comes_first() {
      service.saveInstallerAndBot(installer("E1", "T1", "U1"));
      var wide = installer("E1", null, "U1");
      wide.setBotAccessToken("xoxb-wide");
      service.saveInstallerAndBot(wide);

      assertThat(service.findBot("E1", "T1").getBotAccessToken()).isEqualTo("xoxb-wide");
      assertThat(service.findBot("E1", null).getBotAccessToken()).isEqualTo("xoxb-wide");
    }

    @Test
    void the_installation_is_found_when_slack_gives_the_organization_as_the_team() {
      service.saveInstallerAndBot(installer("E1", null, "U1"));

      assertThat(service.findBot(null, "E1")).isNotNull();
      assertThat(service.findInstaller(null, "E1", "U1")).isNotNull();

      service.deleteAll(null, "E1");
      assertThat(service.findBot("E1", null)).isNull();
      assertThat(service.findInstaller("E1", null, "U1")).isNull();
    }

    @Test
    void the_bot_of_the_workspace_is_found() {
      service.saveInstallerAndBot(installer("E1", "T1", "U1"));

      assertThat(service.findBot("E1", "T1").getBotAccessToken()).isEqualTo("xoxb-T1");
      assertThat(service.findBot("E1", "T2")).isNull();
      assertThat(service.findBot("E1", null)).isNull();
    }

    @Test
    void a_bot_from_before_the_workspace_joined_is_found_refreshed_and_deleted() {
      service.saveInstallerAndBot(installer(null, "T1", "U1"));
      var bot = service.findBot("E1", "T1");
      bot.setBotAccessToken("xoxb-refreshed");

      service.saveBot(bot);
      assertThat(service.findBot("E1", "T1").getBotAccessToken()).isEqualTo("xoxb-refreshed");
      assertThat(service.findBot(null, "T1").getBotAccessToken()).isEqualTo("xoxb-refreshed");

      service.deleteBot(bot);
      assertThat(service.findBot("E1", "T1")).isNull();
      assertThat(service.findBot(null, "T1")).isNull();
    }
  }

  @Nested
  class Deleting {

    @Test
    void a_user_leaves_the_bot_and_the_other_users() {
      service.saveInstallerAndBot(installer(null, "T1", "U1"));
      service.saveInstallerAndBot(installer(null, "T1", "U2"));

      service.deleteInstaller(service.findInstaller(null, "T1", "U1"));

      assertThat(service.findInstaller(null, "T1", "U1")).isNull();
      assertThat(service.findInstaller(null, "T1", "U2")).isNotNull();
      assertThat(service.findBot(null, "T1")).isNotNull();
    }

    @Test
    void a_workspace_leaves_nothing_of_it_behind() {
      service.saveInstallerAndBot(installer(null, "T1", "U1"));
      service.saveInstallerAndBot(installer("E1", "T1", "U2"));
      service.saveInstallerAndBot(installer("E1", "T2", "U1"));

      service.deleteAll("E1", "T1");

      assertThat(service.findBot("E1", "T1")).isNull();
      assertThat(service.findInstaller("E1", "T1", "U1")).isNull();
      assertThat(service.findInstaller("E1", "T1", "U2")).isNull();
      assertThat(service.findBot("E1", "T2")).isNotNull();
    }

    @Test
    void a_workspace_without_an_organization_leaves_the_others() {
      service.saveInstallerAndBot(installer(null, "T1", "U1"));
      service.saveInstallerAndBot(installer(null, "T2", "U1"));

      service.deleteAll(null, "T1");

      assertThat(service.findBot(null, "T1")).isNull();
      assertThat(service.findBot(null, "T2")).isNotNull();
    }

    @Test
    void a_workspace_leaves_the_organization_wide_installation() {
      service.saveInstallerAndBot(installer("E1", null, "U1"));

      service.deleteAll("E1", "T1");
      assertThat(service.findBot("E1", "T1")).isNotNull();

      service.deleteAll("E1", null);
      assertThat(service.findBot("E1", "T1")).isNull();
    }
  }

  @Test
  void instances_can_save_the_same_installation_at_once() throws Exception {
    for (int round = 0; round < 20; round++) {
      var team = "T" + round;

      saveAtOnce(thread -> installer(null, team, "U" + thread % 2));

      assertThat(service.findBot(null, team)).isNotNull();
      assertThat(service.findInstaller(null, team, "U0")).isNotNull();
      assertThat(service.findInstaller(null, team, "U1")).isNotNull();
    }
  }

  @Test
  void different_workspaces_can_install_at_once() throws Exception {
    for (int round = 0; round < 20; round++) {
      var prefix = "T" + round + "-";

      saveAtOnce(thread -> installer(null, prefix + thread, "U1"));

      for (int thread = 0; thread < THREADS; thread++) {
        assertThat(service.findBot(null, prefix + thread)).isNotNull();
      }
    }
  }

  @Test
  void a_save_survives_the_deletion_of_the_row_it_was_about_to_update() throws Exception {
    service.saveInstallerAndBot(installer(null, "T1", "U1"));
    var transaction = new TransactionTemplate(new JdbcTransactionManager(dataSource));
    try (var executor = Executors.newSingleThreadExecutor()) {
      var save =
          transaction.execute(
              status -> {
                jdbc.update("DELETE FROM slack_bot");
                var blocked =
                    executor.submit(() -> service.saveInstallerAndBot(installer(null, "T1", "U1")));
                assertThatThrownBy(() -> blocked.get(300, TimeUnit.MILLISECONDS))
                    .isInstanceOf(TimeoutException.class);
                return blocked;
              });
      save.get();
    }

    assertThat(service.findBot(null, "T1")).isNotNull();
  }

  private void saveAtOnce(IntFunction<Installer> installers) throws Exception {
    var barrier = new CyclicBarrier(THREADS);
    var saves = new ArrayList<Callable<Void>>();
    for (int thread = 0; thread < THREADS; thread++) {
      var installer = installers.apply(thread);
      saves.add(
          () -> {
            barrier.await();
            service.saveInstallerAndBot(installer);
            return null;
          });
    }
    try (var executor = Executors.newFixedThreadPool(THREADS)) {
      for (var save : executor.invokeAll(saves)) {
        save.get();
      }
    }
  }
}
