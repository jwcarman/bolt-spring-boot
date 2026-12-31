---
description: The thirteen handler annotations, the Bolt types each can take, and what a handler may return.
---
# Handlers

`@SlackController` is a Spring `@Component`, so component scanning finds the class. At startup every
annotated method on it is registered with the Bolt `App`.

## Annotations

| Annotation | Value | Request type | Context type |
|---|---|---|---|
| `@SlashCommand` | command name | `SlashCommandRequest` | `SlashCommandContext` |
| `@Event` | event class | `EventsApiPayload<E>` | `EventContext` |
| `@Message` | regular expression | `EventsApiPayload<MessageEvent>` | `EventContext` |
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

A method may take the request, the context, both or neither, in any order, and mix them with the
[parameter annotations](parameters.md).

```java
@Event(AppMentionEvent.class)
public void onMention(EventsApiPayload<AppMentionEvent> payload, EventContext ctx) throws Exception {
  ctx.say("You said: " + payload.getEvent().getText());
}
```

## Return types

| Return type | What Slack gets |
|---|---|
| `void` | An acknowledgement |
| `String` | A 200 response with that text |
| `Response` | Exactly that response |
| anything else | An acknowledgement with the object as JSON |

## Registering by hand

Give the context a `SlackAppCustomizer` bean to reach the `App` itself. The annotated handlers are
registered by a customizer too, so the two work together.

```java
@Bean
SlackAppCustomizer legacyCommand() {
  return app -> app.command("/legacy", (req, ctx) -> ctx.ack("Still works!"));
}
```
