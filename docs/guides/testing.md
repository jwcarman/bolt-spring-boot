---
description: Test Slack handlers as plain methods, or the whole application through Bolt with a mock Slack.
---
# Testing

Handlers that take values rather than Bolt's request types need no Slack and no Spring to test:

```java
class GreetingHandlersTest {

  private final GreetingHandlers handlers = new GreetingHandlers();

  @Test
  void greets_the_user() {
    assertThat(handlers.hello("U123")).isEqualTo("Hello, <@U123>!");
  }
}
```

A modal's form is a record, so a test constructs one:

```java
handlers.onFeedbackSubmit("U456", new FeedbackForm(3, "Great framework!"));
```

The [single-team example's tests](https://github.com/jwcarman/bolt-spring-boot/tree/main/bolt-spring-boot-examples/single-team/src/test/java/org/jwcarman/slack/example)
work this way.

## Through Bolt

`bolt-spring-boot-test` tests the whole application, from the signed request to the handler and its
calls to Slack, without a Slack workspace:

```xml
<dependency>
    <groupId>org.jwcarman.slack</groupId>
    <artifactId>bolt-spring-boot-test</artifactId>
    <version>0.5.0</version>
    <scope>test</scope>
</dependency>
```

Put `@AutoConfigureMockSlack`, which is in that module, on a `@SpringBootTest`. Over HTTP it needs a running server, and give the application a
signing secret and a bot token. Any values will do:

```java
// needs org.jwcarman.slack:bolt-spring-boot-test in test scope
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.jwcarman.slack.bolt.test.AutoConfigureMockSlack;
import org.jwcarman.slack.bolt.test.MockSlack;
import org.jwcarman.slack.bolt.test.SlackSender;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;

@AutoConfigureMockSlack
@SpringBootTest(
    webEnvironment = WebEnvironment.RANDOM_PORT,
    properties = {"slack.signing-secret=secret", "slack.bot-token=xoxb-test"})
class ExampleAppIT {

  @Autowired private SlackSender sender;
  @Autowired private MockSlack slack;

  @Test
  void hello_greets_the_user() {
    var reply = sender.command("/hello");

    assertThat(reply.body()).contains("Hello, <@U1>!");
  }

  @Test
  void a_mention_is_answered_in_the_channel() {
    sender.mention("are you there?");

    assertThat(slack.calls("chat.postMessage"))
        .singleElement()
        .satisfies(call -> assertThat(call.parameter("channel")).isEqualTo("C1"));
  }
}
```

For an application in Socket Mode, set `slack.app-token` to any value instead of the signing secret. It
connects to the mock, and the test needs no server:

```java
@AutoConfigureMockSlack
@SpringBootTest(
    webEnvironment = WebEnvironment.NONE,
    properties = {"slack.app-token=xapp-test", "slack.bot-token=xoxb-test"})
```

### Sending requests

`SlackSender` sends what Slack would, and returns the status and body of the application's reply. Over
HTTP it signs the request with the application's own signing secret. Socket Mode has no status: it is 200
when the application acknowledged the request, and 504 when it did not within three seconds.

| Method | Reaches |
|---|---|
| `command("/hello", "text")` | `@SlashCommand` |
| `message("text")` | `@Message`, `@Event(MessageEvent.class)` |
| `mention("text")` | `@Event(AppMentionEvent.class)` |
| `event(json)` | `@Event` of any other type |
| `clickButton("action-id", "value")` | `@BlockAction` |
| `globalShortcut("callback-id")` | `@GlobalShortcut` |
| `messageShortcut("callback-id", "text")` | `@MessageShortcut` |
| `submitView("callback-id", values)` | `@ViewSubmission` |
| `runFunction("callback-id", inputs, "output")` | `@Function` |
| `interaction(json)` | every other interaction, such as `@ViewClosed` |

`submitView` takes what Slack sends: the inputs by block ID, and in each block by action ID. It rejects
a text input that shares its block, because Slack can't send that:

```java
sender.submitView("submit-feedback", """
    {"rating": {"x1": {"type": "static_select", "selected_option": {"value": "3"}}},
     "comments": {"x2": {"type": "plain_text_input", "value": "Great framework!"}}}""");
```

Requests come from user `U1` in channel `C1` of workspace `T1`. `asUser`, `inChannel` and `inTeam`
return a sender for another one, and `inEnterprise` one for an organization-wide installation.

### The manifest

A handler gets nothing as long as the app's manifest doesn't declare its command, shortcut, event or function. A test can
compare the two:

```java
@Autowired private ApplicationContext context;

@Test
void the_manifest_matches_the_handlers() {
  assertThat(SlackManifest.read(Path.of("manifest.json")).problems(context)).isEmpty();
}
```

#### Start with a manifest for your handlers

If `manifest.json` doesn't exist, the test writes one and fails. It has the commands, shortcuts, events and functions
that your handlers need, with their settings and scopes. Whatever the code doesn't say is a `<TODO>`, and the test
fails until you have replaced them all:

- descriptions
- the host of the request URLs, over HTTP
- where messages come from, for `@Message`
- commands and IDs of handlers with a pattern, and names of shortcuts that would be too long for Slack
- the outputs of a function that returns a `Map` or completes later

Check the rest too: an ID of a user or channel is a `String` in Java, so a function's input for it is a `string` rather
than a `slack#/types/user_id`. The test can't see what you register with Bolt's `App` yourself, or what has no handler,
such as the tabs of the App Home and the `agent_view` of an [agent](agents.md).

The test never changes a manifest that exists.

#### Keep the two in step

After that, the test lists everything that differs. It can't know which side is right, so it shows both:

```text
Slash commands don't match:
  only in the code:     /tikcet (TicketHandlers.create)
  only in the manifest: /ticket
```

If only the code has something, the message has the JSON for the manifest, in case it belongs there:

```text
TicketHandlers.mention handles the event app_mention, but the manifest doesn't declare it.
  If the app should have it, add to settings.event_subscriptions.bot_events:
    "app_mention"
  If not, remove the handler.
```

The test compares commands, shortcuts, events and functions, with the names of a function's inputs and outputs. It also
checks:

- the settings that functions, interactivity and Socket Mode need
- the scopes that events, commands and shortcuts need. For those of your app's own calls, see
  [below](#scopes-for-calls)
- the fields that Slack requires, such as the description of a command

It doesn't look at the types of inputs and outputs, and it reads only JSON.

The manifest may have something without an annotated method: the application registers its handler with Bolt's `App`
itself, or doesn't need one. Name it, and the test ignores it:

```java
SlackManifest.read(Path.of("manifest.json")).ignoring("/legacy", "team_join")
```

#### Scopes for calls

A call to Slack without its scope fails only in Slack, with `missing_scope`. To find that in your tests, name the manifest
where you use the mock:

```java
@AutoConfigureMockSlack(manifest = "manifest.json")
```

Each test of the class then fails if the application makes a call that the manifest has no scope for:

```text
The application called reactions.add, which needs the scope reactions:write, but the manifest's
oauth_config.scopes.bot has only app_mentions:read, chat:write, commands
```

It only sees the calls that your tests cause. Where Slack documents several scopes for a method, one is enough here, but
Slack may want a particular one: `conversations.history` needs `im:history` for a direct message.

### Calls to Slack

`MockSlack` answers every Web API method with `{"ok": true}` and records the call. Replies to a
request's response URL, as `context.respond(...)` sends, are recorded as `MockSlack.RESPONSE_URL`.
Calls and answers are forgotten before each test.

When the application works in the background, as `@Function` handlers do, `slack.awaitCall("chat.postMessage")` waits up to ten
seconds for a call and returns it. Let a test wait for the last call of such work, or that call can turn up in the next test.

To see how a handler copes with an error, set the answer:

```java
slack.answer("views.open", """
    {"ok": false, "error": "expired_trigger_id"}""");
```

### OAuth mode

Save an installation for the workspace in the application's `InstallationService`, with the bot token
`xoxb-` and the workspace's ID, such as `xoxb-T4`. The mock takes that token to belong to `T4`. Then
send from there with `sender.inTeam("T4")`.

For an app installed for a whole Enterprise organization, save an installation with an enterprise ID,
no team ID and the token `xoxb-E1`, and send with `sender.inEnterprise("E1")`. Slack's requests differ
then: a click, for example, has no `team`, and a workflow step has the organization's ID as its team. The sender follows what Slack sent to an app installed in a
real organization.

The examples have such tests:
[Socket Mode](https://github.com/jwcarman/bolt-spring-boot/blob/main/bolt-spring-boot-examples/socket-mode/src/test/java/org/jwcarman/slack/example/socket/SocketModeExampleAppIT.java),
[single-team](https://github.com/jwcarman/bolt-spring-boot/blob/main/bolt-spring-boot-examples/single-team/src/test/java/org/jwcarman/slack/example/ExampleAppIT.java)
and
[OAuth](https://github.com/jwcarman/bolt-spring-boot/blob/main/bolt-spring-boot-examples/oauth/src/test/java/org/jwcarman/slack/example/oauth/OAuthExampleAppIT.java).
