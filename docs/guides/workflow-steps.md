---
description: Offer a method as a custom step of Slack's Workflow Builder with @Function, from the app's manifest to the test.
---
# Workflow steps

Slack's Workflow Builder lets people put together workflows from steps. With `@Function` a method of your
application becomes one of those steps:

```java
@SlackController
public class TicketFunctions {

  public record CreatedTicket(String ticketId) {}

  @Function("create-ticket")
  public CreatedTicket createTicket(String title, int priority) {
    return new CreatedTicket(tickets.create(title, priority));
  }
}
```

The parameters are the step's inputs, and the returned record has its outputs. Later steps of the workflow can use
them.

## The manifest

The value of `@Function` is the function's callback ID in the
[app's manifest](https://docs.slack.dev/reference/app-manifest), which declares the inputs and outputs:

```yaml
_metadata:
  major_version: 2
functions:
  create-ticket:
    title: Create a ticket
    description: Creates a ticket for the support team
    input_parameters:
      properties:
        title:
          type: string
          title: Title
          description: What the ticket is about
        priority:
          type: integer
          title: Priority
          description: 1 is the most urgent
      required: [title, priority]
    output_parameters:
      properties:
        ticket_id:
          type: string
          title: Ticket ID
          description: The new ticket
      required: [ticket_id]
settings:
  org_deploy_enabled: true
  function_runtime: remote
  event_subscriptions:
    bot_events:
      - function_executed
```

Slack needs all three of those settings. A manifest of version 1 has the inputs and outputs without `properties`, and
`is_required` in each of them instead of the list.

Custom steps don't work in a workspace on Slack's free plan. In an Enterprise organization, and in a
[developer sandbox](https://docs.slack.dev/tools/developer-sandboxes), which is one, install the app for the whole
organization. Then an admin adds it to the workspaces that use it. Reinstall the app after you change the manifest.

## Inputs

A parameter gets the input with its name: as written, in kebab case, in snake case, or ignoring case. So
`dueDate` gets the input `due_date`. A record gets all the inputs:

```java
public record NewTicket(String title, int priority, LocalDate dueDate) {}

@Function("create-ticket")
public CreatedTicket createTicket(NewTicket ticket) { ... }
```

| Type in the manifest | Type in Java |
|---|---|
| `string`, `slack#/types/user_id` and the other IDs | `String`, or a type that Spring can convert text to, such as an enum |
| `integer`, `number`, `boolean` | `int`, `BigDecimal`, `boolean` and the like |
| `slack#/types/date` | `LocalDate` |
| `slack#/types/timestamp` | `Instant` |
| `array` of those | `List`, `Set` |

An optional input without a value is `null`, or zero for a primitive. Slack's SDK can't read inputs that are
objects.

If an input's name is nothing like the Java name, say which one you mean with `@FunctionInput("ticket_ref")`, on a
parameter or a component of a record.

Everything that is not an input works as in [other event handlers](parameters.md), such as the `EventContext` and the
`FunctionExecutedEvent` itself. Only `@UserId` and `@ChannelId` stop the application from starting, because Slack
doesn't say who runs a workflow, or where. Declare inputs of the types `slack#/types/user_id` and
`slack#/types/channel_id` instead, and whoever builds the workflow fills them in. When the app is installed for a whole organization, `@TeamId` is the
organization's ID (`E...`), because Slack doesn't say which workspace runs the workflow.

A parameter without a matching input fails the step, and the message lists the inputs there are. The application
can't find that out when it starts, because it doesn't know the manifest, but
[a test can](testing.md#the-manifest).

## Outputs

Return a record, or a `Map` with the names as in the manifest. A record's components find their outputs like the
parameters find their inputs. An enum is sent as its name, an `Instant` as a timestamp, a list as an array, and any
other object as its `toString()`. An output that is `null` is left out. A step without outputs returns `void`.

The method runs in the background, so it may take longer than the three seconds Slack gives other handlers. When
the application stops, it waits for running methods, up to `spring.lifecycle.timeout-per-shutdown-phase` (30 seconds).

## When it fails

An exception fails the step, and Slack sends the person who built the workflow a message about it. To give them a
reason, throw a `FunctionFailedException`:

```java
throw new FunctionFailedException("There is no project called " + project);
```

For any other exception Slack only learns that something went wrong, because its message may hold details that are not
meant for everyone. The application logs every failure, and leaves out the stack trace of a `FunctionFailedException`
without a cause.

## Steps that take a while

A step ends when its method returns. If it has to wait for someone, set `completesLater`, and it goes on until your
application completes it. Here a button does:

```java
@Function(value = "ask-approval", completesLater = true)
public void askApproval(String approver, String document, EventContext ctx) throws Exception {
  ctx.client().chatPostMessage(message -> message
      .channel(approver)
      .text("Please approve " + document)
      .blocks(asBlocks(
          section(section -> section.text(plainText("Please approve " + document))),
          actions(List.of(button(button -> button
              .actionId("approve").text(plainText("Approve")).value(document)))))));
}

@BlockAction("approve")
public void approve(@UserId String userId, ActionContext ctx) throws Exception {
  ctx.complete(Map.of("approved_by", userId));
}
```

`ctx.complete` and `ctx.fail` belong to the step whose message or modal the click comes from. To finish a step from
elsewhere, keep `ctx.getFunctionExecutionId()` and call the Web API's `functions.completeSuccess` with it.

A step that nobody completes or fails leaves the workflow waiting.

## Testing

`SlackSender.runFunction` runs a step, and `MockSlack.awaitCall` waits for its result. See
[Testing](testing.md#through-bolt) for the setup.

```java
@Test
void creates_a_ticket() {
  sender.runFunction("create-ticket", """
      {"title": "Printer", "priority": 1}""", "ticket_id");

  assertThat(slack.awaitCall("functions.completeSuccess").parameter("outputs"))
      .isEqualTo("{\"ticket_id\":\"T-1\"}");
}
```

The last arguments are the names of the outputs that the manifest declares. A failed step calls
`functions.completeError`, with the message as `error`.
