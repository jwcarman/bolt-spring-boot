<h1>
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/assets/logo/lockup-dark.svg">
    <img alt="bolt-spring-boot" src="docs/assets/logo/lockup.svg" width="420">
  </picture>
</h1>

[![CI](https://github.com/jwcarman/bolt-spring-boot/actions/workflows/maven.yml/badge.svg)](https://github.com/jwcarman/bolt-spring-boot/actions/workflows/maven.yml)
[![Maven Central](https://img.shields.io/maven-central/v/org.jwcarman.slack/bolt-spring-boot-autoconfigure)](https://central.sonatype.com/namespace/org.jwcarman.slack)
[![Javadoc](https://img.shields.io/badge/javadoc-API-blue)](https://jwcarman.org/bolt-spring-boot/api/latest/)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](https://opensource.org/licenses/Apache-2.0)
[![Java](https://img.shields.io/badge/dynamic/xml?url=https://raw.githubusercontent.com/jwcarman/bolt-spring-boot/main/pom.xml&query=//*[local-name()='java.release']/text()&label=Java&color=orange)](https://github.com/jwcarman/bolt-spring-boot/blob/main/pom.xml)
[![CodeQL](https://github.com/jwcarman/bolt-spring-boot/actions/workflows/codeql.yml/badge.svg)](https://github.com/jwcarman/bolt-spring-boot/actions/workflows/codeql.yml)
[![OpenSSF Scorecard](https://api.scorecard.dev/projects/github.com/jwcarman/bolt-spring-boot/badge)](https://scorecard.dev/viewer/?uri=github.com/jwcarman/bolt-spring-boot)

[![Maintainability Rating](https://sonarcloud.io/api/project_badges/measure?project=jwcarman_bolt-spring-boot&metric=sqale_rating)](https://sonarcloud.io/summary/new_code?id=jwcarman_bolt-spring-boot)
[![Reliability Rating](https://sonarcloud.io/api/project_badges/measure?project=jwcarman_bolt-spring-boot&metric=reliability_rating)](https://sonarcloud.io/summary/new_code?id=jwcarman_bolt-spring-boot)
[![Security Rating](https://sonarcloud.io/api/project_badges/measure?project=jwcarman_bolt-spring-boot&metric=security_rating)](https://sonarcloud.io/summary/new_code?id=jwcarman_bolt-spring-boot)
[![Quality Gate Status](https://sonarcloud.io/api/project_badges/measure?project=jwcarman_bolt-spring-boot&metric=alert_status)](https://sonarcloud.io/summary/new_code?id=jwcarman_bolt-spring-boot)
[![Coverage](https://sonarcloud.io/api/project_badges/measure?project=jwcarman_bolt-spring-boot&metric=coverage)](https://sonarcloud.io/summary/new_code?id=jwcarman_bolt-spring-boot)

A Spring Boot starter for Slack's [Bolt for Java](https://docs.slack.dev/tools/java-slack-sdk/). Write
Slack handlers as annotated methods that take only the values they need; the starter configures the
Bolt `App`, connects it to Slack, over HTTP or Socket Mode, and calls your methods.

```java
import org.jwcarman.slack.bolt.annotation.SlackController;
import org.jwcarman.slack.bolt.annotation.SlashCommand;
import org.jwcarman.slack.bolt.annotation.bind.UserId;

@SlackController
public class GreetingHandlers {

  @SlashCommand("/hello")
  public String hello(@UserId String userId) {
    return "Hello, <@" + userId + ">!";
  }
}
```

It needs Java 25 or later, Spring Boot 4 and Bolt for Java 1.48 or later.

## Installation

```xml
<dependency>
    <groupId>org.jwcarman.slack</groupId>
    <artifactId>bolt-socket-spring-boot-starter</artifactId>
    <version>0.5.0</version>
</dependency>
```

This starter uses Socket Mode: the app connects to Slack, and needs no public URL. For an app in one
workspace, set two environment variables:

```bash
export SLACK_APP_TOKEN=xapp-...
export SLACK_BOT_TOKEN=xoxb-...
```

To receive requests over HTTP, use `bolt-http-spring-boot-starter`, and `SLACK_SIGNING_SECRET` instead of
the app token.

[Getting Started](https://jwcarman.org/bolt-spring-boot/guides/getting-started/) covers creating the Slack app, and OAuth for apps that
many workspaces install.

## Documentation

- [Getting Started](https://jwcarman.org/bolt-spring-boot/guides/getting-started/): the dependency, the Slack app and a first handler
- [Handlers](https://jwcarman.org/bolt-spring-boot/guides/handlers/): the handler annotations, their Bolt types and what they return
- [Parameters](https://jwcarman.org/bolt-spring-boot/guides/parameters/): injecting values, and binding a modal's fields to a record
- [Workflow steps](https://jwcarman.org/bolt-spring-boot/guides/workflow-steps/): custom steps for Workflow Builder
- [Agents](https://jwcarman.org/bolt-spring-boot/guides/agents/): answering, the working status and the stop button
- [Configuration](https://jwcarman.org/bolt-spring-boot/guides/configuration/): every `slack.*` property
- [Testing](https://jwcarman.org/bolt-spring-boot/guides/testing/): handlers as plain methods, and the whole app through Bolt

Five runnable Slack apps come with a manifest for setup: [one in Socket
Mode](bolt-spring-boot-examples/socket-mode), the quickest to try, [one over
HTTP](bolt-spring-boot-examples/single-team), with most kinds of handlers, [one that many workspaces
install](bolt-spring-boot-examples/oauth) through OAuth, [an agent](bolt-spring-boot-examples/agent), and [one that
opens support tickets](bolt-spring-boot-examples/tickets) from a form.

## Modules

| Module | Artifact | Purpose |
|---|---|---|
| Annotations | `bolt-spring-boot-annotations` | Annotation definitions and `@SlackController` stereotype |
| Core | `bolt-spring-boot-core` | Handler scanning, parameter binding and registration with Bolt, without Spring Boot |
| Autoconfigure | `bolt-spring-boot-autoconfigure` | Auto-configuration, properties, servlet registration, Socket Mode connection |
| JDBC | `bolt-spring-boot-jdbc` | Optional: keeps OAuth installations in your database, encrypted |
| HTTP starter | `bolt-http-spring-boot-starter` | Add this to your project to receive requests over HTTP |
| Socket Mode starter | `bolt-socket-spring-boot-starter` | Or add this one to use Socket Mode, without a web server |
| Test | `bolt-spring-boot-test` | Optional, for tests: sends your app signed requests, with a mock in place of Slack |
| BOM | `bolt-spring-boot-bom` | One version for all of these |
| Examples | `bolt-spring-boot-examples` | Runnable apps for Socket Mode, for HTTP and for OAuth (not published) |

A library that defines handler interfaces can depend on the annotations module alone. It brings in
Bolt and Spring, but not Spring Boot or the auto-configuration.

## Acknowledgements

This is a community project. It is not affiliated with or endorsed by Slack.

Mutation testing runs on [PIT](https://pitest.org) with [Arcmutate](https://www.arcmutate.com),
which reports surviving mutants on every pull request. Arcmutate provides bolt-spring-boot's licence free
of charge. Thank you.

## License

[Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0)
