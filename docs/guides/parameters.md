---
description: What a handler's parameters can be. A modal's fields by name, and the user, channel or command text by annotation.
---
# Parameters

A parameter gets its value in one of three ways:

1. **By type:** the request, the context or, in an event handler, the event itself.
2. **By name:** in a `@ViewSubmission` handler, [the modal's fields](#a-modals-fields), and in a `@Function` handler,
   [the step's inputs](workflow-steps.md#inputs).
3. **By annotation:** everything else, such as the user or the text of a command.

```java
@SlashCommand("/greet")
public Response greet(@UserId String userId, @CommandText String text, SlashCommandContext ctx) {
  return ctx.ack("Hello <@" + userId + ">, you said: " + text);
}
```

The annotations are in `org.jwcarman.slack.bolt.annotation.bind`:

```java
import org.jwcarman.slack.bolt.annotation.bind.CommandText;
import org.jwcarman.slack.bolt.annotation.bind.UserId;
```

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
| `@Function` | only `@TeamId` | | | | |

Slack has [deprecated](https://docs.slack.dev/interactivity/implementing-slash-commands) the user's name
in slash commands and says not to rely on it. Use `@UserId`: in a message, `<@U123>` shows that user's
name.

### The user's name in an event

An event has the user's ID and not the name, so `@UserName` doesn't work with `@Event` and `@Message`. To mention the
user in a message, `<@U123>` is enough. If you need the name itself, ask Slack for it, with the scope `users:read`:

```java
@Event(AppMentionEvent.class)
public void onMention(@UserId String userId, EventContext ctx) throws Exception {
  var response = ctx.client().usersInfo(request -> request.user(userId));
  if (response.isOk()) {
    ctx.say("Hello, " + response.getUser().getRealName() + "!");
  }
}
```

### Values of one kind of request

Three more annotations read one kind of request each:

| Annotation | Handler | Value |
|---|---|---|
| `@CommandText` | `@SlashCommand` | The text after the command |
| `@ActionValue` | `@BlockAction` | The value of the first action |
| `@MessageText` | `@Message`, and `@Event` for `MessageEvent` and `AppMentionEvent` | The message's text |

A parameter with one of these annotations has to be a `String`. An annotation the handler's request does not support, or a
parameter the starter cannot fill, stops the application from starting.

A value the request leaves out is `null`: a button in a modal, for example, has no channel. The user
and channel of an event are the ones Bolt finds in it, and not every event has them.

`@TeamId` is the workspace a request comes from, also when the app is installed for a whole Enterprise
organization. The exception is a [workflow step](workflow-steps.md#inputs), where it is the organization
then. In a channel shared with another company, `@TeamId` can be the other company's workspace, so don't
take it for proof of who your customer is.

## A modal's fields

In a `@ViewSubmission` handler, a record gets everything the user entered:

```java
public record TicketForm(String title, Integer priority) {}

@ViewSubmission("create-ticket")
public void onSubmit(TicketForm ticket) {
  tickets.create(ticket.title(), ticket.priority());
}
```

A parameter that isn't a record gets the field with its name:

```java
@ViewSubmission("create-ticket")
public void onSubmit(@UserId String userId, String title, Integer priority) { ... }
```

Slack allows one input in an input block, so this modal has two of them, with the block IDs `title` and
`priority`:

```java
input(i -> i.blockId("title").label(plainText("Title")).element(plainTextInput(t -> t)))
```

A parameter or component gets the input of the block with its name. If there is no such block, or it has several
inputs, it gets the input whose action ID is its name. A name is tried as written, then in
kebab case, then in snake case, then ignoring case, so `dueDate` finds `dueDate`, `due-date` or
`due_date`.

When the name can't match, name the block with `@Block`, or the action ID with `@ActionId`,
which matches exactly:

```java
public record ContactForm(
    @Block("full-name-block") String fullName,
    @ActionId("email-address-input") String email) {}
```

On a parameter, use `@Block`. `@ActionId` is only for components.

An action ID only has to be unique in its block. If several blocks have the one that is asked for,
name the block with `@Block`. That, or an input that isn't there, throws an
`IllegalArgumentException`. If you forget an annotation such as `@UserId`, that is what happens when the modal is
submitted: the application can't know the fields of your modals when it starts.

Up to 0.4.0, a record needs the `@Form` annotation. It still works.

Names need the `-parameters` compiler flag, which Spring Boot's Maven parent and Gradle plugin turn on.

### A single block

`@Block` reads one block. The input of an input block is converted to the parameter's type:

```java
@ViewSubmission("rename")
public void onRename(@Block("title") String title, @Block("priority") Priority priority) { ... }
```

An actions block can have several inputs, such as menus and date pickers, though no text inputs. It
fills a record, whose components are action IDs:

```java
public record Hours(LocalTime from, LocalTime to) {}

@ViewSubmission("opening-hours")
public void onHours(@Block("hours") Hours hours) { ... }
```

Slack also sends a block action each time the user changes an input in an actions block, before the
modal is submitted. Without a handler for it, Bolt logs a warning and answers with an error. If you
only need the values on submission, use input blocks, or acknowledge the changes:

```java
@BlockAction("from")
public void fromChanged() {}

@BlockAction("to")
public void toChanged() {}
```

Without a value, `@Block` uses the parameter's own name.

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
  public void onSubmit(@Valid TicketForm ticket) { ... }
}
```

An invalid value throws a `ConstraintViolationException` before your method runs, and Slack shows the
user a general error. To show a message next to an input instead, check the value in the handler and
return Slack's errors, keyed by block ID:

```java
return ctx.ackWithErrors(Map.of("priority", "Choose a priority up to 5"));
```
