---
description: Every slack.* property, its default and the mode it applies to.
---
# Configuration

| Property | Default | Mode | What it is |
|---|---|---|---|
| `slack.signing-secret` | | both, required | Verifies that requests come from Slack. Without it the starter configures nothing |
| `slack.events-path` | `/slack/events` | both | Servlet path for events, commands and interactivity |
| `slack.bot-token` | | single-team | The bot token, `xoxb-...` |
| `slack.client-id` | | OAuth | The app's client ID |
| `slack.client-secret` | | OAuth | The app's client secret |
| `slack.oauth.scope` | | OAuth | Bot token scopes, comma-separated |
| `slack.oauth.user-scope` | | OAuth | User token scopes, comma-separated |
| `slack.oauth.install-path` | `/slack/install` | OAuth | Where an installation starts |
| `slack.oauth.redirect-uri-path` | `/slack/oauth_redirect` | OAuth | The redirect URL's path |
| `slack.oauth.completion-url` | | OAuth | Where to go after an installation |
| `slack.oauth.cancellation-url` | | OAuth | Where to go after a cancelled one |

`slack.bot-token`, `slack.signing-secret` and `slack.client-secret` are secrets. Pass them as
environment variables (`SLACK_BOT_TOKEN` and so on) rather than committing them.

## Logging

At `DEBUG`, `org.jwcarman.slack.bolt.autoconfigure` logs each handler as it is registered.
