---
description: Every slack.* property, its default and when it applies.
---
# Configuration

| Property | Default | Applies to | What it is |
|---|---|---|---|
| `slack.signing-secret` | | HTTP, required | Verifies that requests come from Slack |
| `slack.app-token` | | Socket Mode, required | The app-level token, `xapp-...`. Setting it selects Socket Mode |
| `slack.socket-mode.concurrency` | `10` | Socket Mode | How many requests to handle at the same time. Others wait, and Slack gives up on a request after three seconds |
| `slack.events-path` | `/slack/events` | HTTP | Servlet path for events, commands and interactivity |
| `slack.acknowledge-unhandled-events` | `true` | both | Answers with status 200 to [events that no handler matches](handlers.md#events-without-a-handler) |
| `slack.bot-token` | | single-team | The bot token, `xoxb-...` |
| `slack.client-id` | | OAuth | The app's client ID |
| `slack.client-secret` | | OAuth | The app's client secret |
| `slack.oauth.scope` | | OAuth | Bot token scopes, comma-separated |
| `slack.oauth.user-scope` | | OAuth | User token scopes, comma-separated |
| `slack.oauth.install-path` | `/slack/install` | OAuth | Where an installation starts |
| `slack.oauth.redirect-uri-path` | `/slack/oauth_redirect` | OAuth | The redirect URL's path |
| `slack.oauth.completion-url` | | OAuth | Where to go after an installation |
| `slack.oauth.cancellation-url` | | OAuth | Where to go after a cancelled one |

Without a signing secret or an app token the starter configures nothing.

`slack.app-token`, `slack.bot-token`, `slack.signing-secret` and `slack.client-secret` are secrets. Pass them as
environment variables (`SLACK_BOT_TOKEN` and so on) rather than committing them.

To find out at startup that one is missing, name the variables in the configuration. Then the application
doesn't start without them, and says which one it needs:

```yaml
slack:
  app-token: ${SLACK_APP_TOKEN}
  bot-token: ${SLACK_BOT_TOKEN}
```

Quote the client ID if you write it in YAML: `client-id: "1234567890.1234567890123"`. Without the
quotes YAML reads it as a number and changes it. Environment variables don't have this problem.

## Logging

At `DEBUG`, `org.jwcarman.slack.bolt.core` logs each handler as it is registered.
