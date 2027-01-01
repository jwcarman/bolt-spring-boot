---
description: Choose HTTP or Socket Mode, create a Slack app, configure one workspace or OAuth, and write a first slash command.
---
# Getting Started

## Choose how Slack reaches the app

| | HTTP | Socket Mode |
|---|---|---|
| How | Slack sends requests to your app's public URL | Your app connects to Slack, through a WebSocket |
| For | Apps with a public address, and any app in the Slack Marketplace | Apps behind a firewall, on a laptop or without a web server |
| Needs | Signing secret | App-level token |
| Starter | `bolt-http-spring-boot-starter` | `bolt-socket-spring-boot-starter` |

Handlers are the same in both. Slack [compares the two](https://docs.slack.dev/apis/events-api/comparing-http-socket-mode)
in more detail.

=== "Maven, HTTP"

    ```xml
    <dependency>
        <groupId>org.jwcarman.slack</groupId>
        <artifactId>bolt-http-spring-boot-starter</artifactId>
        <version>0.5.0</version>
    </dependency>
    ```

=== "Maven, Socket Mode"

    ```xml
    <dependency>
        <groupId>org.jwcarman.slack</groupId>
        <artifactId>bolt-socket-spring-boot-starter</artifactId>
        <version>0.5.0</version>
    </dependency>
    ```

=== "Gradle"

    ```kotlin
    implementation("org.jwcarman.slack:bolt-http-spring-boot-starter:0.5.0")
    // or
    implementation("org.jwcarman.slack:bolt-socket-spring-boot-starter:0.5.0")
    ```

Up to 0.3.0 there was only HTTP, with `bolt-spring-boot-starter`.

An application can have both starters. It uses Socket Mode when `slack.app-token` is set, and HTTP
otherwise, so the same build can run on a laptop and behind a public URL.

### Use one version

With more than one module, such as a starter and `bolt-spring-boot-test`, import the BOM and leave the
version out everywhere else:

=== "Maven"

    ```xml
    <dependencyManagement>
        <dependencies>
            <dependency>
                <groupId>org.jwcarman.slack</groupId>
                <artifactId>bolt-spring-boot-bom</artifactId>
                <version>0.5.0</version>
                <type>pom</type>
                <scope>import</scope>
            </dependency>
        </dependencies>
    </dependencyManagement>
    ```

=== "Gradle"

    ```kotlin
    implementation(platform("org.jwcarman.slack:bolt-spring-boot-bom:0.5.0"))
    ```

It only sets the versions of this library's modules, not those of Bolt or Spring Boot.

## Choose who installs the app

| | Single-team mode | OAuth mode |
|---|---|---|
| For | An internal tool in one workspace | An app that many workspaces install |
| Needs | Bot token | Client ID and client secret |
| Chosen when | `slack.bot-token` is set | `slack.client-id` and `slack.client-secret` are set |

With both set, the bot token wins. With neither, the application does not start. OAuth mode needs a
web server for its installation page, so with Socket Mode add the HTTP starter as well.

## Create the Slack app

1. Create an app at [api.slack.com/apps](https://api.slack.com/apps), choosing **From scratch**.
2. Under **OAuth & Permissions**, add the bot token scopes your app needs, such as `chat:write`,
   `commands` and `app_mentions:read`.
3. Collect the credentials for how Slack reaches the app, from **Basic Information**:
    - *HTTP:* copy the **Signing Secret**.
    - *Socket Mode:* under **App-Level Tokens**, generate a token with the scope `connections:write`
      (`xapp-...`), and turn on **Socket Mode** in the menu.
4. Collect the credentials for who installs it:
    - *Single-team:* install the app under **Install App** and copy the **Bot User OAuth Token**
      (`xoxb-...`).
    - *OAuth:* copy the **Client ID** and **Client Secret** from **Basic Information**, and under
      **OAuth & Permissions** add the redirect URL `https://your-domain/slack/oauth_redirect`.
5. Turn on each feature you use: every command under **Slash Commands**, **Event Subscriptions**, and
   **Interactivity & Shortcuts** for actions, shortcuts and modals. Over HTTP, point each at
   `https://your-domain/slack/events`. Socket Mode needs no URL.

## Configure

Keep the secrets out of version control; environment variables work without any YAML, since Spring
Boot binds `SLACK_BOT_TOKEN` to `slack.bot-token` by itself.

=== "HTTP, single-team"

    ```bash
    export SLACK_SIGNING_SECRET=...
    export SLACK_BOT_TOKEN=xoxb-...
    ```

=== "Socket Mode, single-team"

    ```bash
    export SLACK_APP_TOKEN=xapp-...
    export SLACK_BOT_TOKEN=xoxb-...
    ```

=== "HTTP, OAuth"

    ```bash
    export SLACK_SIGNING_SECRET=...
    export SLACK_CLIENT_ID=...
    export SLACK_CLIENT_SECRET=...
    export SLACK_OAUTH_SCOPE=app_mentions:read,chat:write,commands
    ```

    People install the app by visiting `https://your-domain/slack/install`. Before production, read
    [Storing installations](deployment.md#storing-installations).

With Spring Security in the application, [let Slack through](deployment.md#spring-security) first,
unless it uses Socket Mode. Without `slack.signing-secret` or `slack.app-token` the starter configures
nothing. Every property is in [Configuration](configuration.md).

## Write a handler

```java
import org.jwcarman.slack.bolt.annotation.BlockAction;
import org.jwcarman.slack.bolt.annotation.SlackController;
import org.jwcarman.slack.bolt.annotation.SlashCommand;
import org.jwcarman.slack.bolt.annotation.bind.UserId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@SlackController
public class MySlackHandlers {

  private static final Logger log = LoggerFactory.getLogger(MySlackHandlers.class);

  @SlashCommand("/hello")
  public String hello(@UserId String userId) {
    return "Hello, <@" + userId + ">!";
  }

  @BlockAction("approve-button")
  public void onApprove(@UserId String userId) {
    log.info("Approved by {}", userId);
  }
}
```

Start the application and run `/hello` in Slack. Next: [Handlers](handlers.md) lists what a method
can handle and return, and [Parameters](parameters.md) what it can ask for.

The manifest has to declare each command, event and shortcut that you add. [A test](testing.md#the-manifest) can write
the manifest for you, and tell you when the two differ.

## Run an example

Each example app comes with a Slack app manifest:

- [Socket Mode](https://github.com/jwcarman/bolt-spring-boot/tree/main/bolt-spring-boot-examples/socket-mode):
  rolls dice. The quickest to try, since it needs no public URL
- [Single-team](https://github.com/jwcarman/bolt-spring-boot/tree/main/bolt-spring-boot-examples/single-team):
  commands, events, shortcuts and modals, over HTTP
- [OAuth](https://github.com/jwcarman/bolt-spring-boot/tree/main/bolt-spring-boot-examples/oauth): an app
  that many workspaces install, over HTTP, with its installations in a database
- [Agent](https://github.com/jwcarman/bolt-spring-boot/tree/main/bolt-spring-boot-examples/agent): answers in its
  Messages tab, with a stop button, in Socket Mode
- [Tickets](https://github.com/jwcarman/bolt-spring-boot/tree/main/bolt-spring-boot-examples/tickets): a form, a
  message with a button, and a manifest that a test keeps up to date, in Socket Mode
