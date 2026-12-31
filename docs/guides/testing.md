---
description: Test Slack handlers as plain methods, or the whole application through Bolt with a fake Slack.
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

To test the whole application, signature check included, start it on a random port and send it the
request Slack would. Two things stand in for Slack:

- **Its signature.** Bolt's `SlackSignature.Generator` signs a body with the signing secret the test
  gives the application.
- **Its Web API.** Bolt calls `auth.test` before it runs a handler, and handlers make calls of their
  own. A `SlackAppCustomizer` in the test sends them all to a small HTTP server:

```java
@Bean
SlackAppCustomizer callFakeSlack(FakeSlack slack) {
  return app -> app.config().getSlack().getConfig().setMethodsEndpointUrlPrefix(slack.url());
}
```

Both examples have such a test, with the `FakeSlack` it uses:
[single-team](https://github.com/jwcarman/bolt-spring-boot/blob/main/bolt-spring-boot-examples/single-team/src/test/java/org/jwcarman/slack/example/ExampleAppIT.java)
and
[OAuth](https://github.com/jwcarman/bolt-spring-boot/blob/main/bolt-spring-boot-examples/oauth/src/test/java/org/jwcarman/slack/example/oauth/OAuthExampleAppIT.java).
