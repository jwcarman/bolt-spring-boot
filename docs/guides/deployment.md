---
description: Run the app behind Spring Security or a context path, and keep the tokens of every workspace that installs it.
---
# Deployment

## Spring Security

Spring Security blocks Slack's requests until you let them through: they carry no login and no CSRF
token. Bolt checks Slack's signature on every request to the events path, so permitting it is safe.

```java
@Bean
@Order(1)
SecurityFilterChain slackSecurity(HttpSecurity http) throws Exception {
  return http.securityMatcher("/slack/**")
      .authorizeHttpRequests(requests -> requests.anyRequest().permitAll())
      .csrf(csrf -> csrf.ignoringRequestMatchers("/slack/events"))
      .build();
}
```

Adjust the paths if you changed `slack.events-path` or the OAuth ones. In OAuth mode this lets anyone
open the install page; Slack asks the person to log in and approve.

## Context path

Under a context path, every URL you give Slack starts with it. With
`server.servlet.context-path=/tools` they are `https://your-domain/tools/slack/events` and
`https://your-domain/tools/slack/oauth_redirect`.

## Storing installations

In OAuth mode Bolt runs the whole flow: the install page, the redirect, and finding the right token
for each request. It keeps the tokens in files on the local disk, which suits development only: a
second instance can't see them, and a new container loses them.

### In your database

Add `bolt-spring-boot-jdbc` to an application that has a `DataSource`, and installations are kept
there. Any number of instances can share it. It is tested with PostgreSQL, MySQL and H2.

```xml
<dependency>
    <groupId>org.jwcarman.slack</groupId>
    <artifactId>bolt-spring-boot-jdbc</artifactId>
    <version>0.5.0</version>
</dependency>
```

It needs two tables, `slack_bot` and `slack_installer`. Create them in one of these ways:

- With [Migratory](https://jwcarman.org/migratory/) in the application, do nothing: the module declares
  its tables, and Migratory creates them. If the application has no Liquibase changelog of its own,
  set `spring.liquibase.enabled=false`.
- With Liquibase, include
  `classpath:org/jwcarman/slack/bolt/jdbc/db/slack-installations-changelog.xml` in your changelog.
- Otherwise copy
  [`schema.sql`](https://github.com/jwcarman/bolt-spring-boot/blob/main/bolt-spring-boot-jdbc/src/main/resources/org/jwcarman/slack/bolt/jdbc/schema.sql)
  into a migration of your own.

[Bulla](https://jwcarman.org/bulla/) encrypts the installations, tokens included, and comes with the
module. Give it a key: the application does not start without one, not even in single-team mode.

```yaml
bulla:
  keys:
    main:
      alg: LOCAL-HKDF-SHA256
      kid: main-2027                # this key's ID. To change keys, add another key with its own ID
      secret: ${BULLA_LOCAL_KEY}    # from: openssl rand -base64 32
```

Keep the secret out of the database and out of version control. If you lose it, every workspace has
to install the app again. Bulla can also use a
[key management service](https://jwcarman.org/bulla/backends/), such as AWS KMS. If the
application already uses Bulla, the store uses the same keys.

You can [change the key](https://jwcarman.org/bulla/concepts/key-rotation/), but not by editing this one: what it has
encrypted could no longer be read. Add the new key beside it with a `kid` of its own, name it in
`bulla.seal.keys` and set the old one's `state` to `decrypt-only`. An installation moves to the new
key when it is next saved, so keep the old key configured.

Two kinds of application have to do more, or Bolt keeps using files on the local disk:

- With several `DataSource` beans and none of them `@Primary`, the starter can't tell which to use.
  Declare the store yourself:

    ```java
    @Bean
    JdbcInstallationService installations(
        @Qualifier("slack") DataSource dataSource, SlackProperties slack, Bulla bulla) {
      return new JdbcInstallationService(dataSource, slack.clientId(), bulla);
    }
    ```

- With [your own `App`](handlers.md#your-own-app) bean, give the store to it.

The [OAuth example](https://github.com/jwcarman/bolt-spring-boot/tree/main/bolt-spring-boot-examples/oauth)
puts all of this together.

### Somewhere else

An `InstallationService` bean of your own takes precedence. Bolt has one for Amazon S3,
`AmazonS3InstallationService`. If you write one, take care that it:

- finds the bot of an organization-wide installation, where there is an enterprise ID but no team ID
- finds it too when the enterprise ID is `null` and the team ID is the organization's (`E...`). That is what
  Slack sends for [workflow steps](workflow-steps.md) and revoked tokens
- keeps the workspace's bot when another user installs the app without bot scopes
- really deletes in `deleteBot`, `deleteInstaller` and `deleteAll`
- encrypts the tokens

An `OAuthStateService` bean is used too. The default keeps the state in a browser cookie, which works
with several instances.

Bolt deletes the tokens of a workspace that uninstalls the app only if you ask it to, and subscribe
to Slack's `app_uninstalled` and `tokens_revoked` events:

```java
@Bean
SlackAppCustomizer tokenRevocation() {
  return app -> app.enableTokenRevocationHandlers();
}
```

## Socket Mode

An application in Socket Mode opens a WebSocket to Slack when it starts, after everything else, and
closes it first when it stops. It needs no web server, public URL or Spring Security rule. The
application does not start if Slack rejects the app token or the WebSocket does not open. Later, Slack's
client reconnects by itself. It checks the connection every five seconds, and logs when it can't
reconnect.

When the application stops, it first waits for the handlers that are running and sends their replies, up
to `spring.lifecycle.timeout-per-shutdown-phase` (30 seconds). Then it disconnects.

Requests come to one connection only, so several instances share them. Each handles ten at the same time,
or what `slack.socket-mode.concurrency` says. A handler that takes longer than
three seconds, or throws, leaves the request unacknowledged: Slack shows the user an error, and sends an
event again.

With both starters, the application has two implementations of Jakarta WebSocket: Tomcat's, and Tyrus for
Slack. If it also uses WebSockets for something else, check that this gets the one it needs.

## Native images

An application can run as a [GraalVM native image](https://docs.spring.io/spring-boot/reference/packaging/native-image/index.html),
over HTTP or in Socket Mode. The library brings the hints for Slack: your handlers, the records
and other types that a modal's inputs fill, the objects they return, and Bolt itself. Its own build sends simulated requests to a native
image, in both modes.

The build is the usual one for Spring Boot:

```xml
<parent>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-parent</artifactId>
    <version>4.2.1</version>
</parent>

<dependencies>
    <dependency>
        <groupId>org.jwcarman.slack</groupId>
        <artifactId>bolt-socket-spring-boot-starter</artifactId>
        <version>0.5.0</version>
    </dependency>
</dependencies>

<build>
    <plugins>
        <plugin>
            <groupId>org.graalvm.buildtools</groupId>
            <artifactId>native-maven-plugin</artifactId>
        </plugin>
        <plugin>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-maven-plugin</artifactId>
        </plugin>
    </plugins>
</build>
```

This makes a container image:

=== "HTTP"

    ```bash
    SLACK_SIGNING_SECRET=any SLACK_BOT_TOKEN=any ./mvnw -Pnative spring-boot:build-image
    ```

=== "Socket Mode"

    ```bash
    SLACK_APP_TOKEN=any SLACK_BOT_TOKEN=any ./mvnw -Pnative spring-boot:build-image
    ```

Spring Boot decides which beans there are while it builds the image. So the build needs the properties
that the application needs to start: the signing secret or, for Socket Mode, the app token, and the
credentials of single-team or OAuth mode. Any value will do. The image reads the real ones when it
starts.

Single-team or OAuth mode can't be changed afterwards. HTTP or Socket Mode can: an image with both
starters uses Socket Mode when it starts with an app token.
