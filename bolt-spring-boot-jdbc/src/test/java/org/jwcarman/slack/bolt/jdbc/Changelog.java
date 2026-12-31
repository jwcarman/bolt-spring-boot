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

import java.io.IOException;
import java.util.Properties;

import javax.sql.DataSource;

import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.support.PropertiesLoaderUtils;

import liquibase.exception.LiquibaseException;
import liquibase.integration.spring.SpringLiquibase;

/** Creates the tables with the changelog that Migratory is told about. */
final class Changelog {

  private Changelog() {}

  static void runIn(DataSource dataSource) throws IOException, LiquibaseException {
    var liquibase = new SpringLiquibase();
    liquibase.setDataSource(dataSource);
    liquibase.setResourceLoader(new DefaultResourceLoader());
    liquibase.setChangeLog(migratoryDeclaration().getProperty("changelog"));
    liquibase.afterPropertiesSet();
  }

  static Properties migratoryDeclaration() throws IOException {
    return PropertiesLoaderUtils.loadAllProperties("META-INF/migratory.properties");
  }
}
