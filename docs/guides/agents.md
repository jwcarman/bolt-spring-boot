---
description: Build a Slack agent with Spring Boot. Answer in the Messages tab, show that the agent is working, and let people stop it.
---
# Agents

A Slack [agent](https://docs.slack.dev/ai/developing-agents) is an app that people talk to in its Messages tab. Each
thread there is a session, and Slack shows when the agent is working on it. For your application, an agent is a few events and
Web API methods, so it needs no annotations of its own.

This guide follows the [agent example](https://github.com/jwcarman/bolt-spring-boot/tree/main/bolt-spring-boot-examples/agent),
which you can run. It needs Slack's SDK 1.61.0 or later, the version the starter brings in.

## The manifest

`agent_view` makes the app an agent:

```yaml
features:
  app_home:
    messages_tab_enabled: true
    messages_tab_read_only_enabled: false
  bot_user:
    display_name: Agent Example
  agent_view:
    agent_description: Counts the words of your question
    suggested_prompts:
      - title: Count some words
        message: How many words does this question have?
oauth_config:
  scopes:
    bot: [assistant:write, chat:write, im:history]
settings:
  event_subscriptions:
    bot_events: [message.im, agent_session_stopped, app_context_changed]
```

Some features of agents need a paid workspace or a free
[developer sandbox](https://docs.slack.dev/tools/developer-sandboxes).

An older app may have `assistant_view` instead, which Slack deprecates in February 2027. The
[change to `agent_view`](https://docs.slack.dev/ai/migrating-to-agent-messaging) can't be undone.

## Answering

A question is a message in a direct channel. The first message of a session has no `thread_ts`, so its own
timestamp names the thread:

```java
@Event(MessageEvent.class)
public void question(MessageEvent message, EventContext context)
    throws IOException, SlackApiException {
  var thread = message.getThreadTs() == null ? message.getTs() : message.getThreadTs();
  var session = new Session(context.client(), message.getChannel(), thread);
  session.working();

  var worker = Thread.ofVirtual().unstarted(() -> answer(message, session));
  working.put(thread, worker);
  worker.start();
}
```

Slack gives a handler three seconds, and a language model often takes longer. So the handler only reports that the
agent is working, and another thread does the work:

```java
private void answer(MessageEvent message, Session session) {
  try {
    session.say(assistant.answer(message.getText()));
    session.done();
  } catch (InterruptedException _) {
    // the stop button's handler does the rest
    Thread.currentThread().interrupt();
  } catch (IOException | SlackApiException | RuntimeException e) {
    log.error("No answer", e);
    giveUp(session);
  } finally {
    working.remove(session.thread(), Thread.currentThread());
  }
}
```

`Session` is a small record of the example that keeps the client, the channel and the thread together:

```java
private record Session(MethodsClient client, String channel, String thread) {

  void say(String text) throws IOException, SlackApiException {
    client.chatPostMessage(message -> message.channel(channel).threadTs(thread).text(text));
  }

  void working() throws IOException, SlackApiException {
    status("processing");
  }

  void done() throws IOException, SlackApiException {
    status("active");
  }

  private void status(String status) throws IOException, SlackApiException {
    client.agentsSessionsSetStatus(
        session -> session.channelId(channel).threadTs(thread).status(status));
  }
}
```

An answer does not end the `processing` status. Set `active` when the agent is done, also after an error. Otherwise the
user sees it working for an hour, until Slack gives up on it. The status `suspended` means that the agent waits for the user, and
`closed` that the session is over.

Each new status also changes the question's message, and Slack reports that with a `message_changed` event. Without a
handler it is acknowledged and ignored. Handle it if you want to know about the change:

```java
@Event(MessageChangedEvent.class)
public void messageChanged(MessageChangedEvent changed) {
  log.debug("Message {} changed", changed.getMessage().getTs());
}
```

If your app gets the messages of channels as well, check `message.getChannelType()`, which is `im` here.

## The stop button

Slack shows a stop button while the status is `processing`, but only to apps that subscribe to
`agent_session_stopped`. It changes nothing by itself: stop the work, say so, and set the status:

```java
@Event(AgentSessionStoppedEvent.class)
public void stop(AgentSessionStoppedEvent stopped, EventContext context)
    throws IOException, SlackApiException {
  var worker = working.remove(stopped.getThreadTs());
  if (worker != null) {
    worker.interrupt();
  }
  var session = new Session(context.client(), stopped.getChannel(), stopped.getThreadTs());
  session.say("Stopped.");
  session.done();
}
```

The map of running work is in memory. If several instances of your application run, the click can reach another
one than the question did, and they have to tell each other.

## What the user is looking at

Apps that subscribe to `app_context_changed` also get the channel, canvas, list or message that the user has open, in
each question:

```java
AppContext context = message.getAppContext();
```

Its entities are in order of relevance, and it can be `null` or empty. The event itself says when the user opens
something else. If you don't need that, [the test of your manifest](testing.md#the-manifest) still wants a handler, or
`handledElsewhere("app_context_changed")`:

```java
@Event(AppContextChangedEvent.class)
public void contextChanged(AppContextChangedEvent changed) {
  log.debug("{} is looking at {}", changed.getUser(), changed.getContext());
}
```

## More events

- `AppHomeOpenedEvent` tells when someone opens the app. Its `getTab()` is `messages` for the Messages tab
- `AgentSessionTitleChangedEvent` tells when the user renames a session. Your app does it with
  `agentsSessionsRename`

## Testing

`SlackSender.event` sends any of these events, and `MockSlack.awaitCall` waits for the answer:

```java
sender.event("""
    {"type": "message", "channel": "D1", "channel_type": "im", "user": "U1", "ts": "1.1",
     "text": "How are you?"}""");

assertThat(slack.awaitCall("chat.postMessage").parameter("text")).isEqualTo("That was 3 words.");
```

The [example's test](https://github.com/jwcarman/bolt-spring-boot/blob/main/bolt-spring-boot-examples/agent/src/test/java/org/jwcarman/slack/example/agent/AgentExampleAppIT.java)
has the rest, the stop button included.
