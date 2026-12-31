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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;

/** The store in H2, with the tables of the SQL script. */
class H2InstallationServiceTest extends JdbcInstallationServiceContract {

  private static final EmbeddedDatabase DATABASE =
      new EmbeddedDatabaseBuilder()
          .setType(EmbeddedDatabaseType.H2)
          .addScript("org/jwcarman/slack/bolt/jdbc/schema.sql")
          .build();

  @Override
  DataSource dataSource() {
    return DATABASE;
  }

  @Test
  void gives_up_on_a_conflict_that_does_not_go_away() {
    var database =
        new EmbeddedDatabaseBuilder()
            .generateUniqueName(true)
            .setType(EmbeddedDatabaseType.H2)
            .addScript("org/jwcarman/slack/bolt/jdbc/schema.sql")
            .build();
    new JdbcTemplate(database).execute("CREATE UNIQUE INDEX one_bot ON slack_bot (client_id)");
    var service = new JdbcInstallationService(database, "client", bulla);
    service.saveInstallerAndBot(installer(null, "T1", "U1"));
    var second = installer(null, "T2", "U1");

    assertThatThrownBy(() -> service.saveInstallerAndBot(second))
        .isInstanceOf(DuplicateKeyException.class);
    assertThat(service.findInstaller(null, "T2", "U1")).isNull();
  }
}
