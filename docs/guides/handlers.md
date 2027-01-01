---
description: The fourteen handler annotations, the Bolt types each can take, and what a handler may return.
---
# Handlers

`@SlackController` is a Spring `@Component`, so component scanning finds the class. At startup every
annotated method on it is registered with the Bolt `App`.

`@SlackController` and the annotations below are in the package `org.jwcarman.slack.bolt.annotation`. Those for
[parameters](parameters.md), such as `@UserId`, are in `org.jwcarman.slack.bolt.annotation.bind`.

## Annotations

| Annotation | Value | Request type | Context type |
|---|---|---|---|
| `@SlashCommand` | command name | `SlashCommandRequest` | `SlashCommandContext` |
| `@Event` | event class | the event, or `EventsApiPayload<E>` | `EventContext` |
| `@Message` | regular expression | `MessageEvent`, or `EventsApiPayload<MessageEvent>` | `EventContext` |
| `@BlockAction` | action ID | `BlockActionRequest` | `ActionContext` |
| `@BlockSuggestion` | action ID | `BlockSuggestionRequest` | `BlockSuggestionContext` |
| `@GlobalShortcut` | callback ID | `GlobalShortcutRequest` | `GlobalShortcutContext` |
| `@MessageShortcut` | callback ID | `MessageShortcutRequest` | `MessageShortcutContext` |
| `@ViewSubmission` | callback ID | `ViewSubmissionRequest` | `ViewSubmissionContext` |
| `@ViewClosed` | callback ID | `ViewClosedRequest` | `DefaultContext` |
| `@DialogSubmission` | callback ID | `DialogSubmissionRequest` | `DialogSubmissionContext` |
| `@DialogSuggestion` | callback ID | `DialogSuggestionRequest` | `DialogSuggestionContext` |
| `@DialogCancellation` | callback ID | `DialogCancellationRequest` | `DialogCancellationContext` |
| `@AttachmentAction` | callback ID | `AttachmentActionRequest` | `AttachmentActionContext` |
| `@Function` | callback ID | `FunctionExecutedEvent`, or `EventsApiPayload<FunctionExecutedEvent>` | `EventContext` |

`@Function` makes a step for Slack's Workflow Builder. It has [its own guide](workflow-steps.md), and what the next
sections say about return types and exceptions does not apply to it.

The controller and its handler methods can have any visibility. Annotations on an interface's methods
count too. Two handlers for the same command, ID, event or pattern stop the application from
starting.

A method may take the request, the context, both or neither, in any order, and mix them with the
[parameter annotations](parameters.md).

```java
@Event(AppMentionEvent.class)
public void onMention(AppMentionEvent mention, EventContext ctx) throws Exception {
  ctx.say("You said: " + mention.getText());
}
```

## Property placeholders

Every value in that table except `@Event`'s, which is a class, and every `pattern` can hold `${...}` placeholders. They
are resolved against the application's properties, as in `@Scheduled` or `@RequestMapping`:

```java
@SlashCommand("${myapp.commands.hello:/hello}")
public String hello(@UserId String userId) {
  return "Hello, <@" + userId + ">!";
}
```

Here `myapp.commands.hello` names the command, and `/hello` is the default. That lets a development
and a production app share a workspace, each with its own command names. A placeholder with no
default whose property is not set stops the application from starting.

In `@Message` and in a `pattern`, placeholders are resolved before the pattern is compiled, so a property can hold part
of a regular expression. `#{...}` expressions are not supported.

## Patterns

When part of an ID varies, handle all of them with a regular expression. Every annotation for a command,
an action ID or a callback ID takes a `pattern` instead of a value:

```java
@BlockAction(pattern = "approve-.*")
public void approve(@ActionValue String requestId) { ... }
```

The pattern has to match the whole ID. A handler for the exact ID goes first: with an additional
`@BlockAction("approve-all")`, that button never reaches the handler above. An ID that the patterns of
two handlers match is an error, since neither is the better one.

## Messages

`@Message`'s regular expression has to match the whole text: `hello` does not match "hello there",
`.*hello.*` does. When several patterns match a message, only one handler runs.

An `@Event(MessageEvent.class)` handler receives the messages that no pattern matches.

## App Home

To show something on the app's Home tab, publish a view when a user opens it:

```java
import static com.slack.api.model.block.Blocks.asBlocks;
import static com.slack.api.model.block.Blocks.section;
import static com.slack.api.model.block.composition.BlockCompositions.markdownText;
import static com.slack.api.model.view.Views.view;

import com.slack.api.bolt.context.builtin.EventContext;
import com.slack.api.model.event.AppHomeOpenedEvent;
import org.jwcarman.slack.bolt.annotation.Event;
import org.jwcarman.slack.bolt.annotation.SlackController;

@SlackController
public class HomeHandlers {

  @Event(AppHomeOpenedEvent.class)
  public void onHomeOpened(AppHomeOpenedEvent opened, EventContext ctx) throws Exception {
    if (!"home".equals(opened.getTab())) {
      return;
    }
    ctx.client().viewsPublish(publish -> publish
        .userId(opened.getUser())
        .view(view(view -> view
            .type("home")
            .blocks(asBlocks(
                section(section -> section.text(markdownText("Welcome, <@" + opened.getUser() + ">!"))))))));
  }
}
```

Turn on the **Home Tab** under **App Home** in the app's settings, and subscribe to the event `app_home_opened`. Slack
sends it for the Messages tab too, so check `getTab()`.

## Events without a handler

Slack sends an app every event it subscribes to, such as each message in its channels, and wants status 200 for all of
them. So an event that no handler matches is acknowledged, and Bolt logs it at `DEBUG`. The same goes for a handler that
returns another status. If Slack should send an event again, throw an exception.

With `slack.acknowledge-unhandled-events: false`, Bolt's own default, Slack gets status 404 for such an event, sends it up
to three more times, and may pause a busy app's events if too many fail. Commands and interactions without a handler
always get a 404. An `AppConfig` bean of your own decides this itself, with `allEventsApiAutoAckEnabled`.

## Return types

| Return type | What Slack gets |
|---|---|
| `void` | An acknowledgement |
| `String` | A 200 response with that text. Not in `@ViewSubmission`, where Slack rejects text |
| `Response` | Exactly that response |
| anything else | An acknowledgement with the object as JSON |

Primitives and asynchronous types, such as `CompletableFuture`, stop the application from starting.

Slack gives a handler three seconds to answer, and Bolt acknowledges when the method returns. Hand
slow work to another thread, for example by calling an `@Async` method of another bean, and send its
result with `ctx.respond` or the Web API.

## Exceptions

Unchecked exceptions, `IOException` and `SlackApiException` reach Bolt as the handler threw them.
Any other checked exception is the cause of a `SlackHandlerInvocationException`. Bolt's servlet logs
the exception and answers with status 500.

## Registering by hand

Give the context a `SlackAppCustomizer` bean to reach the `App` itself. The annotated handlers are
registered by a customizer too, so the two work together.

```java
@Bean
SlackAppCustomizer legacyCommand() {
  return app -> app.command("/legacy", (req, ctx) -> ctx.ack("Still works!"));
}
```

Controllers and other beans can inject the `App`. Handlers are registered once all beans exist, so
it has none yet in a constructor or a `@PostConstruct` method.

## Your own `App`

An `AppConfig` bean replaces the one built from the `slack.*` properties. An `App` bean replaces both,
and still gets the annotated handlers and the customizers. Either way `slack.signing-secret` has to be
set, since that switches the starter on.

In OAuth mode, an `App` of your own also has to be told where to keep the installations. The starter
does that only for the `App` it creates: without the lines below, Bolt keeps the tokens in unencrypted
files on the local disk, even with `bolt-spring-boot-jdbc` or an `InstallationService` bean in the
application.

```java
@Bean
App app(AppConfig config, InstallationService installations) {
  return new App(config).asOAuthApp(true).service(installations);
}
```

This needs an `AppConfig` bean of your own too, since an `App` bean replaces the starter's. Pass an
`OAuthStateService` bean to `service` in the same way. If you only want to change the configuration,
declare just the `AppConfig` bean: the starter's `App` then still gets both services.
