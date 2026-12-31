# Bolt Spring Boot OAuth Example

A Slack app that any workspace can install. It receives requests over HTTP. For an app in one workspace, see the
[simpler example](../single-team).

- People install it from `/slack/install`.
- `bolt-spring-boot-jdbc` keeps the installations in a database, here an H2 file in `data/`.
- [Bulla](https://jwcarman.org/bulla/) encrypts them.
- [Migratory](https://jwcarman.org/migratory/) creates the tables.
- When a workspace uninstalls the app, its tokens are deleted.

## Setup

### 1. Start ngrok

Slack needs a public URL to reach the app. Start [ngrok](https://ngrok.com/) and note the
forwarding URL:

```bash
ngrok http 8080
```

### 2. Create a Slack app

1. In [`manifest.json`](manifest.json), replace `https://your-domain` with your ngrok URL.
2. At [api.slack.com/apps](https://api.slack.com/apps), choose **Create New App**, then **From an app
   manifest**, and paste it.
3. Copy the **Client ID**, **Client Secret** and **Signing Secret** from **Basic Information**.
4. To install the app in other workspaces than your own, turn on **Public Distribution** under
   **Manage Distribution**.

### 3. Create an encryption key

```bash
openssl rand -base64 32
```

Keep the key: the app can't read its database without it. If you lose it, delete `data/` and install
the app again.

### 4. Run the app

```bash
export SLACK_CLIENT_ID=your-client-id
export SLACK_CLIENT_SECRET=your-client-secret
export SLACK_SIGNING_SECRET=your-signing-secret
export BULLA_LOCAL_KEY=your-encryption-key
./mvnw install -DskipTests
./mvnw spring-boot:run -pl bolt-spring-boot-examples/oauth
```

If Slack could not verify the events URL when you created the app, verify it now under **Event
Subscriptions**.

## Try it out

1. Open `/slack/install` on your ngrok URL and add the app to a workspace.
2. In that workspace, send `/hello-oauth`. The reply names the workspace.
3. Restart the app and send it again: the installation is still there.
4. Remove the app from the workspace, and its rows are deleted.

[`OAuthExampleAppIT`](src/test/java/org/jwcarman/slack/example/oauth/OAuthExampleAppIT.java) tests the
app over HTTP, without Slack.
