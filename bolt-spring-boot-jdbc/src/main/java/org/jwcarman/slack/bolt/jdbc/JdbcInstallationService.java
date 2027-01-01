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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import javax.sql.DataSource;

import org.jwcarman.bulla.Bulla;
import org.jwcarman.bulla.Envelope;
import org.jwcarman.bulla.Kind;
import org.jwcarman.bulla.Opener;
import org.jwcarman.bulla.Sealer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionTemplate;

import com.slack.api.bolt.model.Bot;
import com.slack.api.bolt.model.Installer;
import com.slack.api.bolt.model.builtin.DefaultBot;
import com.slack.api.bolt.model.builtin.DefaultInstaller;
import com.slack.api.bolt.service.InstallationService;
import com.slack.api.bolt.util.JsonOps;

/**
 * Keeps the bots and users that installed the app in the tables {@code slack_bot} and {@code
 * slack_installer}, encrypted by Bulla. It uses standard SQL only, and any number of instances can
 * share the tables.
 *
 * <p>An organization-wide installation is found before one of the workspace, and an installation
 * made before the workspace joined its organization is still found. Only the latest installation is
 * kept.
 */
public class JdbcInstallationService implements InstallationService {

  private static final Logger log = LoggerFactory.getLogger(JdbcInstallationService.class);

  /** Stands for an absent ID, since a primary key cannot hold null. */
  private static final String NONE = "none";

  private static final int MAX_RETRIES = 5;

  private static final String BOT_KEY = "client_id = ? AND enterprise_id = ? AND team_id = ?";
  private static final String INSTALLER_KEY = BOT_KEY + " AND user_id = ?";

  // The context ties a value to its row, so that it does not open in another one.
  private static final Kind<BotKey, String> BOT =
      Kind.ofString("bolt-spring-boot.bot", BotKey.class)
          .context("client", BotKey::clientId)
          .context("enterprise", BotKey::enterpriseId)
          .context("team", BotKey::teamId);

  private static final Kind<InstallerKey, String> INSTALLER =
      Kind.ofString("bolt-spring-boot.installer", InstallerKey.class)
          .context("client", InstallerKey::clientId)
          .context("enterprise", InstallerKey::enterpriseId)
          .context("team", InstallerKey::teamId)
          .context("user", InstallerKey::userId);

  private static final String DELETE_BOT = "DELETE FROM slack_bot WHERE " + BOT_KEY;
  private static final String DELETE_INSTALLER =
      "DELETE FROM slack_installer WHERE " + INSTALLER_KEY;
  private static final String DELETE_INSTALLERS = "DELETE FROM slack_installer WHERE " + BOT_KEY;

  private final JdbcOperations jdbc;
  private final TransactionOperations transaction;
  private final String clientId;
  private final Table<BotKey> bots;
  private final Table<InstallerKey> installers;

  /**
   * Creates a service.
   *
   * @param dataSource the database that has the tables
   * @param clientId the Slack app's client ID, so that several apps can share the tables
   * @param bulla encrypts the installations, tokens included
   */
  public JdbcInstallationService(DataSource dataSource, String clientId, Bulla bulla) {
    this.jdbc = new JdbcTemplate(dataSource);
    this.transaction = new TransactionTemplate(new JdbcTransactionManager(dataSource));
    this.clientId = clientId;
    this.bots =
        new Table<>(
            "SELECT data FROM slack_bot WHERE " + BOT_KEY,
            "UPDATE slack_bot SET data = ? WHERE " + BOT_KEY,
            "INSERT INTO slack_bot (data, client_id, enterprise_id, team_id) VALUES (?, ?, ?, ?)",
            bulla.sealer(BOT),
            bulla.opener(BOT));
    this.installers =
        new Table<>(
            "SELECT data FROM slack_installer WHERE " + INSTALLER_KEY,
            "UPDATE slack_installer SET data = ? WHERE " + INSTALLER_KEY,
            "INSERT INTO slack_installer (data, client_id, enterprise_id, team_id, user_id)"
                + " VALUES (?, ?, ?, ?, ?)",
            bulla.sealer(INSTALLER),
            bulla.opener(INSTALLER));
  }

  /**
   * Whether earlier installations are kept.
   *
   * @return {@code false}
   */
  @Override
  public boolean isHistoricalDataEnabled() {
    return false;
  }

  /**
   * Rejects a request to keep earlier installations.
   *
   * @param isHistoricalDataEnabled {@code false}, the only value supported
   */
  @Override
  public void setHistoricalDataEnabled(boolean isHistoricalDataEnabled) {
    if (isHistoricalDataEnabled) {
      throw new UnsupportedOperationException("Only the latest installation is kept.");
    }
  }

  @Override
  public void saveInstallerAndBot(Installer installer) {
    save(
        () -> {
          saveInstaller(installer);
          // Without bot scopes there is no bot token, and the workspace may already have a bot.
          if (installer.getBotAccessToken() != null) {
            saveOneBot(installer.toBot());
          }
        });
  }

  @Override
  public void saveBot(Bot bot) {
    save(() -> saveOneBot(bot));
  }

  private void saveInstaller(Installer installer) {
    write(installers, key(installer), installer);
  }

  private void saveOneBot(Bot bot) {
    write(bots, key(bot.getEnterpriseId(), bot.getTeamId()), bot);
  }

  @Override
  public void deleteBot(Bot bot) {
    jdbc.update(DELETE_BOT, key(bot.getEnterpriseId(), bot.getTeamId()).columns());
  }

  @Override
  public void deleteInstaller(Installer installer) {
    jdbc.update(DELETE_INSTALLER, key(installer).columns());
  }

  /**
   * Deletes the bot and all users of a workspace, or of an organization-wide installation when
   * there is no team ID.
   */
  @Override
  public void deleteAll(String enterpriseId, String teamId) {
    var place = Place.of(enterpriseId, teamId);
    var keys = new ArrayList<BotKey>();
    keys.add(key(place.enterpriseId(), place.teamId()));
    if (enterpriseId != null && teamId != null) {
      keys.add(key(null, teamId));
    }
    transaction.executeWithoutResult(
        status ->
            keys.forEach(
                key -> {
                  jdbc.update(DELETE_BOT, key.columns());
                  jdbc.update(DELETE_INSTALLERS, key.columns());
                }));
  }

  @Override
  public Bot findBot(String enterpriseId, String teamId) {
    return places(enterpriseId, teamId).stream()
        .map(place -> read(bots, key(place.enterpriseId(), place.teamId()), DefaultBot.class))
        .flatMap(Optional::stream)
        .findFirst()
        .orElse(null);
  }

  @Override
  public Installer findInstaller(String enterpriseId, String teamId, String userId) {
    return places(enterpriseId, teamId).stream()
        .map(
            place ->
                read(
                    installers,
                    key(place.enterpriseId(), place.teamId(), userId),
                    DefaultInstaller.class))
        .flatMap(Optional::stream)
        .findFirst()
        .orElse(null);
  }

  /**
   * Where to look for an installation, in order: the whole organization, the workspace in it, and
   * the workspace from before it joined. What is found is returned as it was stored, so that saving
   * or deleting it affects the same row.
   */
  private static List<Place> places(String enterpriseId, String teamId) {
    if (enterpriseId == null || teamId == null) {
      return List.of(Place.of(enterpriseId, teamId));
    }
    return List.of(
        new Place(enterpriseId, null), new Place(enterpriseId, teamId), new Place(null, teamId));
  }

  /**
   * Saves in one transaction, and tries all of it again when another save gets in the way. That
   * happens in two ways. Another instance inserts the same row first, so the insert is rejected; by
   * the next try the row is there to update. Or the database ends one of two transactions that wait
   * for each other.
   */
  private void save(Runnable writes) {
    for (int retry = 0; ; retry++) {
      try {
        transaction.executeWithoutResult(status -> writes.run());
        return;
      } catch (DuplicateKeyException | ConcurrencyFailureException e) {
        if (retry == MAX_RETRIES) {
          throw e;
        }
        log.debug("Another save got in the way of this Slack installation, trying again", e);
      }
    }
  }

  /**
   * Looks for the row before updating it. In MySQL an update that finds no row locks the gap where
   * the row belongs, and saves of different installations then block each other's inserts. The row
   * can still be deleted in between, so an update that finds nothing is followed by an insert.
   */
  private <K extends Key> void write(Table<K> table, K key, Object installation) {
    var arguments = new ArrayList<Object>();
    arguments.add(table.sealer().seal(key, JsonOps.toJsonString(installation)).text());
    arguments.addAll(Arrays.asList(key.columns()));
    if (!exists(table, key) || jdbc.update(table.update(), arguments.toArray()) == 0) {
      jdbc.update(table.insert(), arguments.toArray());
    }
  }

  private <K extends Key> boolean exists(Table<K> table, K key) {
    return !jdbc.queryForList(table.select(), key.columns()).isEmpty();
  }

  private <K extends Key, T> Optional<T> read(Table<K> table, K key, Class<T> type) {
    return jdbc
        .query(table.select(), (row, number) -> row.getString("data"), key.columns())
        .stream()
        .findFirst()
        .map(data -> table.opener().open(key, Envelope.fromText(data)).value())
        .map(json -> JsonOps.fromJson(json, type));
  }

  private BotKey key(String enterpriseId, String teamId) {
    return new BotKey(clientId, orNone(enterpriseId), orNone(teamId));
  }

  private InstallerKey key(String enterpriseId, String teamId, String userId) {
    return new InstallerKey(clientId, orNone(enterpriseId), orNone(teamId), orNone(userId));
  }

  private InstallerKey key(Installer installer) {
    return key(installer.getEnterpriseId(), installer.getTeamId(), installer.getInstallerUserId());
  }

  private static String orNone(String id) {
    return id == null ? NONE : id;
  }

  private record Place(String enterpriseId, String teamId) {

    /**
     * For some events, such as those of workflow steps, Slack gives the organization's ID as the
     * team's. It starts with an E, and a workspace's with a T.
     */
    private static Place of(String enterpriseId, String teamId) {
      return enterpriseId == null && teamId != null && teamId.startsWith("E")
          ? new Place(teamId, null)
          : new Place(enterpriseId, teamId);
    }
  }

  private sealed interface Key {
    Object[] columns();
  }

  private record BotKey(String clientId, String enterpriseId, String teamId) implements Key {
    @Override
    public Object[] columns() {
      return new Object[] {clientId, enterpriseId, teamId};
    }
  }

  private record InstallerKey(String clientId, String enterpriseId, String teamId, String userId)
      implements Key {
    @Override
    public Object[] columns() {
      return new Object[] {clientId, enterpriseId, teamId, userId};
    }
  }

  private record Table<K extends Key>(
      String select,
      String update,
      String insert,
      Sealer<K, String> sealer,
      Opener<K, String> opener) {}
}
