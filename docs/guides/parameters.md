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

The annotations are in `org.jwcarman.slack.bolt.annotation.bind`.

## Which handler supports which

| | `@UserId` `@TeamId` | `@UserName` | `@ChannelId` | `@TriggerId` | `@ResponseUrl` |
|---|:-:|:-:|:-:|:-:|:-:|
| `@SlashCommand` | ✓ | ✓ | ✓ | ✓ | ✓ |
| `@BlockAction` | ✓ | ✓ | ✓ | ✓ | ✓ |
| `@BlockSuggestion` | ✓ | ✓ | ✓ | | |
| `@GlobalShortcut` | ✓ | ✓ | | ✓ | |
| `@MessageShortcut` | ✓ | ✓ | ✓ | ✓ | ✓ |
| `@ViewSubmission` | ✓ | ✓ | | ✓ | |
| `@ViewClosed` | ✓ | ✓ | | | |
| `@DialogSubmission` | ✓ | ✓ | ✓ | | ✓ |
| `@DialogSuggestion` | ✓ | ✓ | ✓ | | |
| `@DialogCancellation` | ✓ | ✓ | ✓ | | ✓ |
| `@AttachmentAction` | ✓ | ✓ | ✓ | ✓ | ✓ |
| `@Event`, `@Message` | ✓ | | ✓ | | |

Three more read one kind of request each:

| Annotation | Handler | Value |
|---|---|---|
| `@CommandText` | `@SlashCommand` | The text after the command |
| `@ActionValue` | `@BlockAction` | The value of the first action |
| `@MessageText` | `@Message`, and `@Event` for `MessageEvent` and `AppMentionEvent` | The message's text |

The parameter has to be a `String`. An annotation the handler's request does not support, or a
parameter the starter cannot fill, stops the application from starting.

A value the request leaves out is `null`: a button in a modal, for example, has no channel. The user
and channel of an event are the ones Bolt finds in it, and not every event has them.

`@TeamId` is the workspace a request comes from, also when the app is installed for a whole Enterprise
organization. In a channel shared with another company, that can be the other company's workspace, so
don't take it for proof of who your customer is.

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
| date picker | `String` or `LocalDate` |
| time picker | `String` or `LocalTime` |
| date-time picker | `Instant`, or a number type for seconds since the epoch |
| static or external select, radio buttons | `String`, the option's value |
| static or external multi-select, checkboxes | `List<String>`, the options' values |
| user, conversation or channel select | `String`, the ID |
| user, conversation or channel multi-select | `List<String>` |
| rich text, file | Bolt's own model types |

Spring's `ConversionService` turns the value into the component's type, such as `String` to
`Integer`, or a list of option values to a `Set` of enum constants.

### Empty inputs

An optional input that the user left empty is `null`, or an empty collection where several values are
possible. A primitive component gets `0` or `false`, so use `Integer` rather than `int` to tell an
empty number from zero.

## Validation

Spring's method validation works on handlers. Add `spring-boot-starter-validation`, put `@Validated`
on the controller, and constrain the parameters:

```java
public record TicketForm(@NotBlank String title, @Max(5) Integer priority) {}

@Validated
@SlackController
public class TicketHandlers {

  @ViewSubmission("create-ticket")
  public void onSubmit(@Block("ticket-details") @Valid TicketForm ticket) { ... }
}
```

An invalid value throws a `ConstraintViolationException` before your method runs, and Slack shows the
user a general error. To show a message next to an input instead, check the value in the handler and
return Slack's errors, keyed by block ID:

```java
return ctx.ackWithErrors(Map.of("ticket-details", "Choose a priority up to 5"));
```
