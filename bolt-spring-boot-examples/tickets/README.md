# Bolt Spring Boot Tickets Example

A Slack app for support tickets. `/ticket` opens a form, the submitted ticket is posted to a channel, and the
first person to press its **Claim** button gets it. It uses
[Socket Mode](https://docs.slack.dev/apis/events-api/using-socket-mode), so it needs no public URL.

It shows a modal whose inputs fill a record, errors next to an input, a button that replaces its message, and
a manifest that a test keeps in step with the handlers.

## Setup

### 1. Create a Slack App

1. Go to [api.slack.com/apps](https://api.slack.com/apps) and click **Create New App**
2. Choose **From an app manifest**, select your workspace and paste [`manifest.json`](manifest.json)
3. Under **Basic Information**, **App-Level Tokens**, generate a token with the scope
   `connections:write` and copy it (`xapp-...`)
4. Under **Install App**, install it to your workspace and copy the **Bot User OAuth Token**
   (`xoxb-...`)
5. Choose a channel for the tickets, invite the app's bot to it, and copy the channel's ID (`C...`)

### 2. Run the App

```bash
export SLACK_APP_TOKEN=xapp-your-token
export SLACK_BOT_TOKEN=xoxb-your-token
export TICKETS_CHANNEL=C-your-channel
./mvnw install -DskipTests
./mvnw spring-boot:run -pl bolt-spring-boot-examples/tickets
```

## Try It Out

- `/ticket Printer is on fire` opens the form with the title filled in
- Submit it, and press **Claim** on the ticket in the channel
- Open a second ticket with the title of one that nobody has claimed: the form shows an error

The tickets are in memory. A real app would keep them in a database, so that they survive a restart and several
instances can share them.

## Testing

`TicketsExampleAppIT` runs the whole app against a mock of Slack.
