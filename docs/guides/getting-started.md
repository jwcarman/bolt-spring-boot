---
description: Add the starter, create a Slack app, configure one workspace or OAuth, and write a first slash command.
---
# Getting Started

## Add the starter

=== "Maven"

    ```xml
    <dependency>
        <groupId>org.jwcarman.slack</groupId>
        <artifactId>bolt-spring-boot-starter</artifactId>
        <version>0.3.0</version>
    </dependency>
    ```

=== "Gradle"

    ```kotlin
    implementation("org.jwcarman.slack:bolt-spring-boot-starter:0.3.0")
    ```

## Choose a mode

| | Single-team mode | OAuth mode |
|---|---|---|
| For | An internal tool in one workspace | An app that many workspaces install |
| Needs | Bot token and signing secret | Client ID, client secret and signing secret |
| Chosen when | `slack.bot-token` is set | `slack.client-id` and `slack.client-secret` are set |

With both set, the bot token wins. With neither, the application does not start.

## Create the Slack app

1. Create an app at [api.slack.com/apps](https://api.slack.com/apps), choosing **From scratch**.
2. Under **OAuth & Permissions**, add the bot token scopes your app needs, such as `chat:write`,
   `commands` and `app_mentions:read`.
3. Copy the **Signing Secret** from **Basic Information**.
4. Collect the mode's credentials:
    - *Single-team:* install the app under **Install App** and copy the **Bot User OAuth Token**
      (`xoxb-...`).
    - *OAuth:* copy the **Client ID** and **Client Secret** from **Basic Information**, and under
      **OAuth & Permissions** add the redirect URL `https://your-domain/slack/oauth_redirect`.
5. Point Slack at `https://your-domain/slack/events` for each feature you use: every command under
   **Slash Commands**, **Event Subscriptions**, and **Interactivity & Shortcuts** for actions,
   shortcuts and modals.

## Configure

Keep the secrets out of version control; environment variables work without any YAML, since Spring
Boot binds `SLACK_BOT_TOKEN` to `slack.bot-token` by itself.

=== "Single-team"

    ```bash
    export SLACK_BOT_TOKEN=xoxb-...
    export SLACK_SIGNING_SECRET=...
    ```

=== "OAuth"

    ```bash
    export SLACK_CLIENT_ID=...
    export SLACK_CLIENT_SECRET=...
    export SLACK_SIGNING_SECRET=...
    export SLACK_OAUTH_SCOPE=app_mentions:read,chat:write,commands
    ```

    People install the app by visiting `https://your-domain/slack/install`. Before production, read
    [Storing installations](deployment.md#storing-installations).

With Spring Security in the application, [let Slack through](deployment.md#spring-security) first.
Without `slack.signing-secret` the starter configures nothing. Every property is in
[Configuration](configuration.md).

## Write a handler

```java
@SlackController
public class MySlackHandlers {

  private static final Logger log = LoggerFactory.getLogger(MySlackHandlers.class);

  @SlashCommand("/hello")
  public String hello(@UserName String name) {
    return "Hello, " + name + "!";
  }

  @BlockAction("approve-button")
  public void onApprove(@UserId String userId) {
    log.info("Approved by {}", userId);
  }
}
```

Start the application and run `/hello` in Slack. Next: [Handlers](handlers.md) lists what a method
can handle and return, and [Parameters](parameters.md) what it can ask for.

## Run an example

Both example apps come with a Slack app manifest:

- [Single-team](https://github.com/jwcarman/bolt-spring-boot/tree/main/bolt-spring-boot-examples/single-team):
  commands, events, shortcuts and modals
- [OAuth](https://github.com/jwcarman/bolt-spring-boot/tree/main/bolt-spring-boot-examples/oauth): an app
  that many workspaces install, with its installations in a database
