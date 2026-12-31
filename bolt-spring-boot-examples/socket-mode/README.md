# Bolt Spring Boot Socket Mode Example

A Slack app that rolls dice. It uses [Socket Mode](https://docs.slack.dev/apis/events-api/using-socket-mode):
the app connects to Slack, so it needs no web server, no public URL and no tunnel such as ngrok. It is
the quickest example to try.

For apps that receive requests over HTTP, see the [single-team](../single-team) and [OAuth](../oauth)
examples.

## Setup

### 1. Create a Slack App

1. Go to [api.slack.com/apps](https://api.slack.com/apps) and click **Create New App**
2. Choose **From an app manifest**, select your workspace and paste [`manifest.json`](manifest.json)
3. Under **Basic Information**, **App-Level Tokens**, generate a token with the scope
   `connections:write` and copy it (`xapp-...`)
4. Under **Install App**, install it to your workspace and copy the **Bot User OAuth Token**
   (`xoxb-...`)

### 2. Run the App

```bash
export SLACK_APP_TOKEN=xapp-your-token
export SLACK_BOT_TOKEN=xoxb-your-token
./mvnw install -DskipTests
./mvnw spring-boot:run -pl bolt-spring-boot-examples/socket-mode
```

## Try It Out

- `/roll` rolls a die, with a button to roll again
- Invite the bot to a channel and mention it: `@Dice Example hello`

## Testing

`SocketModeExampleAppIT` runs the whole app against a mock of Slack. It is written as for an app that
uses HTTP, but needs no server.
