---
description: Ask for the user, channel, command text or a modal's fields by annotation, and which handlers support each.
---
# Parameters

Annotate a parameter and the starter reads its value from the request:

```java
@SlashCommand("/greet")
public Response greet(@UserId String userId, @CommandText String text, SlashCommandContext ctx) {
  return ctx.ack("Hello <@" + userId + ">, you said: " + text);
}
```

The annotations are in `org.jwcarman.slack.bolt.autoconfigure.annotations.bind`.

## Which handler supports which

| | `@UserId` `@UserName` `@TeamId` | `@ChannelId` | `@TriggerId` | `@ResponseUrl` |
|---|:-:|:-:|:-:|:-:|
| `@SlashCommand` | ✓ | ✓ | ✓ | ✓ |
| `@BlockAction` | ✓ | ✓ | ✓ | ✓ |
| `@BlockSuggestion` | ✓ | ✓ | | |
| `@GlobalShortcut` | ✓ | | ✓ | |
| `@MessageShortcut` | ✓ | ✓ | ✓ | ✓ |
| `@ViewSubmission` | ✓ | | ✓ | |
| `@ViewClosed` | ✓ | | | |
| `@DialogSubmission` | ✓ | ✓ | | ✓ |
| `@DialogSuggestion` | ✓ | ✓ | | |
| `@DialogCancellation` | ✓ | ✓ | | ✓ |
| `@AttachmentAction` | ✓ | ✓ | ✓ | ✓ |
| `@Event`, `@Message` | | | | |

Three more read one kind of request each:

| Annotation | Handler | Value |
|---|---|---|
| `@CommandText` | `@SlashCommand` | The text after the command |
| `@ActionValue` | `@BlockAction` | The value of the first action |
| `@MessageText` | `@Message`, and `@Event` for `MessageEvent` and `AppMentionEvent` | The message's text |

!!! warning "Unsupported combinations fail when the handler is called"
    Startup does not check them: the first request throws an `IllegalArgumentException`. In an
    `@Event` or `@Message` handler, take the payload and read the user and channel from the event.

## A modal's fields

In a `@ViewSubmission` handler, `@Block` binds one input block to a record:

```java
public record TicketForm(String title, Integer priority) {}

@ViewSubmission("create-ticket")
public void onSubmit(@Block("ticket-details") TicketForm ticket) {
  tickets.create(ticket.title(), ticket.priority());
}
```

The annotation's value is the block ID, and each component of the record is an action ID in that
block. A name is tried as written, then in kebab case, then in snake case, then ignoring case, so
`ticketDetails` finds `ticketDetails`, `ticket-details` or `ticket_details`. A block or field that
isn't there throws an `IllegalArgumentException`.

Without a value, `@Block` uses the parameter's own name. That needs the `-parameters` compiler flag,
which Spring Boot's Maven parent and Gradle plugin turn on.

When a field's name can't match its action ID, name the ID:

```java
public record ContactForm(
    @ActionId("full-name-input") String fullName,
    @ActionId("email-address-input") String email) {}
```

`@ActionId` matches exactly.

### Input types

| Input | Value |
|---|---|
| plain text, URL, email, number | `String` |
| date picker, time picker | `String` |
| static or external select | `String`, the option's value |
| static or external multi-select | `List<String>` |
| user, conversation or channel select | `String`, the ID |
| user, conversation or channel multi-select | `List<String>` |
| rich text, file | Bolt's own model types |

Spring's `ConversionService` turns the value into the component's type, such as `String` to
`Integer`. Other inputs, including checkboxes, radio buttons and date-time pickers, are not
supported yet and throw an `IllegalArgumentException`; read them from the `ViewSubmissionRequest`.
