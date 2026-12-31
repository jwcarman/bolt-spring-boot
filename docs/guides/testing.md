---
description: Test Slack handlers as plain methods, or the whole application through Bolt with a mock Slack.
---
# Testing

Handlers that take values rather than Bolt's request types need no Slack and no Spring to test:

```java
class GreetingHandlersTest {

  private final GreetingHandlers handlers = new GreetingHandlers();

  @Test
  void greets_the_user_by_name() {
    assertThat(handlers.hello("James")).isEqualTo("Hello, James!");
  }
}
```

A modal's form is a record, so a test constructs one:

```java
handlers.onFeedbackSubmit("U456", new FeedbackForm("Great framework!"));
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
    <version>${bolt-spring-boot.version}</version>
    <scope>test</scope>
</dependency>
```

Put `@AutoConfigureMockSlack` on a `@SpringBootTest` with a running server, and give the application a
signing secret and a bot token. Any values will do:

```java
@AutoConfigureMockSlack
@SpringBootTest(
    webEnvironment = WebEnvironment.RANDOM_PORT,
    properties = {"slack.signing-secret=secret", "slack.bot-token=xoxb-test"})
class ExampleAppIT {

  @Autowired private SlackSender sender;
  @Autowired private MockSlack slack;

  @Test
  void hello_greets_the_user() {
    var reply = sender.asUser("U1", "James").command("/hello");

    assertThat(reply.body()).contains("Hello, James!");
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

### Sending requests

`SlackSender` sends what Slack would, signed with the application's own signing secret, and returns the
status and body of the application's reply.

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
| `interaction(json)` | every other interaction, such as `@ViewClosed` |

Requests come from user `U1` in channel `C1` of workspace `T1`. `asUser`, `inChannel` and `inTeam`
return a sender for another one, and `inEnterprise` one for an organization-wide installation.

### Calls to Slack

`MockSlack` answers every Web API method with `{"ok": true}` and records the call. Replies to a
request's response URL, as `context.respond(...)` sends, are recorded as `MockSlack.RESPONSE_URL`.
Calls and answers are forgotten before each test.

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
then: a click, for example, has no `team`. The sender follows what Slack sent to an app in a real
organization for commands, clicks, mentions and the uninstallation; shortcuts and modals follow the
same pattern.

Both examples have such a test:
[single-team](https://github.com/jwcarman/bolt-spring-boot/blob/main/bolt-spring-boot-examples/single-team/src/test/java/org/jwcarman/slack/example/ExampleAppIT.java)
and
[OAuth](https://github.com/jwcarman/bolt-spring-boot/blob/main/bolt-spring-boot-examples/oauth/src/test/java/org/jwcarman/slack/example/oauth/OAuthExampleAppIT.java).
