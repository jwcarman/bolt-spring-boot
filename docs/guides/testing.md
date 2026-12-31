---
description: Test Slack handlers as plain methods, without Slack, a server or mocks.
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
