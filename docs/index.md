---
description: Build Slack apps in Spring Boot with annotated handler methods instead of hand-wired Bolt registrations.
---
<div class="jw-hero" markdown>

<p class="jw-hero__logo">
  <img src="assets/logo/bubble.svg#only-light" alt="" width="112" height="112">
  <img src="assets/logo/bubble-dark.svg#only-dark" alt="" width="112" height="112">
</p>

# bolt-spring-boot

<p class="jw-hero__tagline">Slack apps as Spring controllers.</p>

</div>

bolt-spring-boot is a Spring Boot starter for Slack's
[Bolt for Java](https://docs.slack.dev/tools/java-slack-sdk/). Annotate a class with
`@SlackController`, annotate its methods with the commands, events and actions they handle, and
declare only the values each method needs. The starter configures the Bolt `App`, connects it
to Slack, over HTTP or [Socket Mode](guides/getting-started.md), and calls your methods.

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

A handler is a plain method that takes plain values, so a test calls it directly.

!!! warning "bolt-spring-boot is young"
    Until 1.0, a new minor version may change the API. The
    [changelog](https://github.com/jwcarman/bolt-spring-boot/blob/main/CHANGELOG.md) says what has
    changed.

## Requirements

Java 25 or later, Spring Boot 4 and Bolt for Java 1.48 or later.

## Modules

| Module | What it is for |
|---|---|
| `bolt-http-spring-boot-starter` | What an application adds to receive requests over HTTP: the auto-configuration, Bolt and the web starter |
| `bolt-socket-spring-boot-starter` | What an application adds to use Socket Mode: the same without a web server, with a WebSocket client |
| `bolt-spring-boot-annotations` | The annotations alone, for a library that defines handlers without the auto-configuration |
| `bolt-spring-boot-core` | Handler scanning, parameter binding and registration with Bolt, without Spring Boot |
| `bolt-spring-boot-autoconfigure` | The auto-configuration, properties, servlet registration and Socket Mode connection |
| `bolt-spring-boot-jdbc` | Optional: keeps the installations of an OAuth app in your database, encrypted |
| `bolt-spring-boot-test` | Optional, for tests: sends the application signed requests, with a mock in place of Slack |
| `bolt-spring-boot-bom` | [One version](guides/getting-started.md#use-one-version) for all of these |

The group ID is `org.jwcarman.slack`. The repository also has five runnable
[example apps](https://github.com/jwcarman/bolt-spring-boot/tree/main/bolt-spring-boot-examples), which
are not published.

Start with [Getting Started](guides/getting-started.md).
