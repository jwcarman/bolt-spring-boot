# Bolt Spring Boot Agent Example

A Slack app that is an [agent](https://docs.slack.dev/ai/developing-agents): people talk to it in its Messages
tab, see that it is working, and can stop it. In place of a language model, it counts the words of the
question. The [guide](https://jwcarman.org/bolt-spring-boot/guides/agents/) explains how it works.

It needs version 1.61.0 of Slack's SDK, or later.

## Setup

### 1. Create a Slack App

1. Go to [api.slack.com/apps](https://api.slack.com/apps) and click **Create New App**
2. Choose **From an app manifest**, select your workspace and paste [`manifest.json`](manifest.json)
3. Under **Basic Information**, **App-Level Tokens**, generate a token with the scope
   `connections:write` and copy it (`xapp-...`)
4. Under **Install App**, install it to your workspace and copy the **Bot User OAuth Token**
   (`xoxb-...`)

Slack offers some features of agents only in paid workspaces, and in the free
[developer sandboxes](https://docs.slack.dev/tools/developer-sandboxes).

### 2. Run the App

```bash
export SLACK_APP_TOKEN=xapp-your-token
export SLACK_BOT_TOKEN=xoxb-your-token
./mvnw install -DskipTests
./mvnw spring-boot:run -pl bolt-spring-boot-examples/agent
```

## Try It Out

- Open the app in Slack and ask it something. It takes a second for each word
- Ask something long, and click the stop button

## Testing

`AgentExampleAppIT` runs the whole app against a mock of Slack.
