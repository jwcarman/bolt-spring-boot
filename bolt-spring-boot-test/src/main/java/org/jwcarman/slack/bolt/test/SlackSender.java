/*
 * Copyright © 2026 James Carman
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.jwcarman.slack.bolt.test;

import java.util.Collection;
import java.util.List;
import java.util.Set;

import org.jwcarman.slack.bolt.test.SlackTransport.RequestType;

import com.google.gson.JsonArray;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Sends requests to the application under test as Slack does: through Socket Mode if the
 * application is connected that way, otherwise over HTTP, signed with its signing secret. Each
 * method returns once the application has answered.
 *
 * <p>Requests come from the user {@link #DEFAULT_USER_ID} in the channel {@link
 * #DEFAULT_CHANNEL_ID} of the workspace {@link #DEFAULT_TEAM_ID}, unless {@link #asUser}, {@link
 * #inChannel}, {@link #inTeam} or {@link #inEnterprise} says otherwise. Those return a new sender
 * and leave this one as it is.
 */
public final class SlackSender {

  /** The workspace requests come from. */
  public static final String DEFAULT_TEAM_ID = "T1";

  /** The channel requests come from. */
  public static final String DEFAULT_CHANNEL_ID = "C1";

  /** The user requests come from. */
  public static final String DEFAULT_USER_ID = "U1";

  /** The name of the user requests come from. */
  public static final String DEFAULT_USER_NAME = "user";

  /** The trigger ID of every request that has one. */
  public static final String TRIGGER_ID = "trigger-1";

  /** The ID of every run of a workflow function, which completes or fails it. */
  public static final String FUNCTION_EXECUTION_ID = "Fx1";

  private static final String CALLBACK_ID = "callback_id";
  private static final String CHANNEL = "channel";
  private static final String ENTERPRISE_ID = "enterprise_id";
  private static final String IS_ENTERPRISE_INSTALL = "is_enterprise_install";
  private static final String MESSAGE = "message";
  private static final String TEAM_ID = "team_id";
  private static final String TEXT = "text";
  private static final String TYPE = "type";
  private static final String TIMESTAMP = "1700000000.000100";

  /** What only an input block can hold, and that holds one element. */
  private static final Set<String> INPUT_BLOCK_ONLY =
      Set.of(
          "plain_text_input", "email_text_input", "url_text_input", "number_input", "file_input");

  private final SlackTransport transport;
  private final String responseUrl;
  private final Sender sender;

  /** The enterprise ID is {@code null} unless the app is installed for a whole organization. */
  private record Sender(
      String enterpriseId, String teamId, String channelId, String userId, String userName) {}

  SlackSender(SlackTransport transport, String responseUrl) {
    this(
        transport,
        responseUrl,
        new Sender(null, DEFAULT_TEAM_ID, DEFAULT_CHANNEL_ID, DEFAULT_USER_ID, DEFAULT_USER_NAME));
  }

  private SlackSender(SlackTransport transport, String responseUrl, Sender sender) {
    this.transport = transport;
    this.responseUrl = responseUrl;
    this.sender = sender;
  }

  /**
   * Sends as another user.
   *
   * @param userId the user's ID
   * @param userName the user's name
   * @return a sender for that user
   */
  public SlackSender asUser(String userId, String userName) {
    return with(
        new Sender(sender.enterpriseId(), sender.teamId(), sender.channelId(), userId, userName));
  }

  /**
   * Sends from another channel.
   *
   * @param channelId the channel's ID
   * @return a sender for that channel
   */
  public SlackSender inChannel(String channelId) {
    return with(
        new Sender(
            sender.enterpriseId(), sender.teamId(), channelId, sender.userId(), sender.userName()));
  }

  /**
   * Sends from another workspace.
   *
   * @param teamId the workspace's ID
   * @return a sender for that workspace
   */
  public SlackSender inTeam(String teamId) {
    return with(
        new Sender(
            sender.enterpriseId(), teamId, sender.channelId(), sender.userId(), sender.userName()));
  }

  /**
   * Sends as if the app were installed for a whole Enterprise organization, rather than for one
   * workspace. Requests still come from the workspace, which belongs to the organization. Only the
   * events of workflow steps and of the installation itself name the organization instead, as
   * Slack's do.
   *
   * @param enterpriseId the organization's ID
   * @return a sender for that organization
   */
  public SlackSender inEnterprise(String enterpriseId) {
    return with(
        new Sender(
            enterpriseId, sender.teamId(), sender.channelId(), sender.userId(), sender.userName()));
  }

  /**
   * Sends a slash command without text.
   *
   * @param command the command, such as {@code /hello}
   * @return the application's reply
   */
  public SlackReply command(String command) {
    return command(command, "");
  }

  /**
   * Sends a slash command.
   *
   * @param command the command, such as {@code /hello}
   * @param text what the user typed after it
   * @return the application's reply
   */
  public SlackReply command(String command, String text) {
    var form = new JsonObject();
    form.addProperty("command", command);
    form.addProperty(TEXT, text);
    form.addProperty(TEAM_ID, sender.teamId());
    form.addProperty("channel_id", sender.channelId());
    form.addProperty("user_id", sender.userId());
    form.addProperty("user_name", sender.userName());
    form.addProperty("trigger_id", TRIGGER_ID);
    form.addProperty("response_url", responseUrl);
    if (organizationWide()) {
      form.addProperty(ENTERPRISE_ID, sender.enterpriseId());
      form.addProperty(IS_ENTERPRISE_INSTALL, "true");
    }
    return transport.send(RequestType.COMMAND, form);
  }

  /**
   * Posts a message in the channel.
   *
   * @param text the message
   * @return the application's reply, which does not have the handler's own messages. Those are in
   *     {@link MockSlack#calls()}.
   */
  public SlackReply message(String text) {
    return event(textEvent(MESSAGE, text));
  }

  /**
   * Mentions the application in the channel.
   *
   * @param text the message
   * @return the application's reply, which does not have the handler's own messages. Those are in
   *     {@link MockSlack#calls()}.
   */
  public SlackReply mention(String text) {
    return event(textEvent("app_mention", text));
  }

  /**
   * Runs a workflow function, as a step of a workflow does. The reply only acknowledges that: the
   * function runs in the background. {@link MockSlack#awaitCall} waits for it to call {@code
   * functions.completeSuccess} or {@code functions.completeError}.
   *
   * @param callbackId the function's callback ID
   * @param inputs the inputs by name, such as <code>{"title": "Printer", "priority": 2}</code>
   * @param outputNames the names of the outputs, as the app's manifest declares them
   * @return the application's reply
   */
  public SlackReply runFunction(String callbackId, String inputs, String... outputNames) {
    var values = object(inputs);
    var function = id("Fn1");
    function.addProperty(CALLBACK_ID, callbackId);
    function.addProperty(TYPE, "app");
    function.add("input_parameters", parameters(values.keySet()));
    function.add("output_parameters", parameters(List.of(outputNames)));
    var event = payload("function_executed");
    event.add("function", function);
    event.add("inputs", values);
    event.addProperty("function_execution_id", FUNCTION_EXECUTION_ID);
    event.addProperty("workflow_execution_id", "Wx1");
    event.addProperty("event_ts", TIMESTAMP);
    event.addProperty("bot_access_token", "xwfp-1");
    return event(event);
  }

  private static JsonArray parameters(Collection<String> names) {
    var parameters = new JsonArray();
    for (var name : names) {
      var parameter = new JsonObject();
      parameter.addProperty("name", name);
      parameters.add(parameter);
    }
    return parameters;
  }

  /**
   * Sends any other event.
   *
   * @param json the event itself, such as {@code {"type": "app_uninstalled"}}. What Slack puts
   *     around it is added.
   * @return the application's reply
   */
  public SlackReply event(String json) {
    return event(object(json));
  }

  /**
   * Clicks a button in a message.
   *
   * @param actionId the button's action ID
   * @param value the button's value
   * @return the application's reply
   */
  public SlackReply clickButton(String actionId, String value) {
    var action = new JsonObject();
    action.addProperty(TYPE, "button");
    action.addProperty("action_id", actionId);
    action.addProperty("value", value);
    var actions = new JsonArray();
    actions.add(action);
    var payload = payload("block_actions");
    payload.add(CHANNEL, id(sender.channelId()));
    payload.add("actions", actions);
    return interaction(payload);
  }

  /**
   * Runs a global shortcut.
   *
   * @param callbackId the shortcut's callback ID
   * @return the application's reply
   */
  public SlackReply globalShortcut(String callbackId) {
    var payload = payload("shortcut");
    payload.addProperty(CALLBACK_ID, callbackId);
    return interaction(payload);
  }

  /**
   * Runs a shortcut on a message.
   *
   * @param callbackId the shortcut's callback ID
   * @param text the text of the message
   * @return the application's reply
   */
  public SlackReply messageShortcut(String callbackId, String text) {
    var payload = payload("message_action");
    payload.addProperty(CALLBACK_ID, callbackId);
    payload.add(CHANNEL, id(sender.channelId()));
    payload.add(MESSAGE, textEvent(MESSAGE, text));
    return interaction(payload);
  }

  /**
   * Submits a modal.
   *
   * @param callbackId the modal's callback ID
   * @param values what the user entered, as Slack sends it: an object with the blocks by block ID,
   *     of objects with the inputs by action ID, such as <code>{"feedback": {"comments": {"type":
   *     "plain_text_input", "value": "Great!"}}}</code>
   * @return the application's reply, which is empty when the modal closes
   * @throws IllegalArgumentException if a block has several inputs, one of them such as a text,
   *     which only fits in an input block. That has just one.
   */
  public SlackReply submitView(String callbackId, String values) {
    var state = new JsonObject();
    var inputs = object(values);
    inputs.asMap().forEach((blockId, block) -> requirePossible(blockId, block.getAsJsonObject()));
    state.add("values", inputs);
    var view = new JsonObject();
    view.addProperty(TYPE, "modal");
    view.addProperty(CALLBACK_ID, callbackId);
    view.add("state", state);
    var payload = payload("view_submission");
    payload.add("view", view);
    return interaction(payload);
  }

  private static void requirePossible(String blockId, JsonObject block) {
    var alone =
        block.asMap().values().stream()
            .map(input -> input.getAsJsonObject().get(TYPE).getAsString())
            .filter(INPUT_BLOCK_ONLY::contains)
            .findFirst();
    if (block.size() > 1 && alone.isPresent()) {
      throw new IllegalArgumentException(
          "Slack can't send this: block '%s' has several inputs, but a %s has a block of its own"
              .formatted(blockId, alone.get()));
    }
  }

  /**
   * Sends any other interaction, such as a choice in a menu or a closed modal.
   *
   * @param json the payload, with its {@code type}. The user, the workspace, the trigger ID and the
   *     response URL are added when it does not have them.
   * @return the application's reply
   */
  public SlackReply interaction(String json) {
    return interaction(object(json));
  }

  private SlackSender with(Sender other) {
    return new SlackSender(transport, responseUrl, other);
  }

  private SlackReply event(JsonObject event) {
    var envelope = payload("event_callback");
    envelope.addProperty("api_app_id", "A1");
    envelope.add("event", event);
    if (organizationWide()) {
      addOrganization(envelope, event.get(TYPE).getAsString());
    } else {
      envelope.addProperty(TEAM_ID, sender.teamId());
    }
    return transport.send(RequestType.EVENT, envelope);
  }

  /** Some events come from the organization, and do not say which workspace it is about. */
  private void addOrganization(JsonObject envelope, String eventType) {
    switch (eventType) {
      case "app_uninstalled" -> envelope.addProperty(ENTERPRISE_ID, sender.enterpriseId());
      // Slack really does put the organization's ID there
      case "tokens_revoked", "function_executed" ->
          envelope.addProperty(TEAM_ID, sender.enterpriseId());
      default -> {
        envelope.addProperty(TEAM_ID, sender.teamId());
        envelope.addProperty(ENTERPRISE_ID, sender.enterpriseId());
        envelope.add("authorizations", authorizations());
      }
    }
  }

  private JsonArray authorizations() {
    var authorization = new JsonObject();
    authorization.addProperty(ENTERPRISE_ID, sender.enterpriseId());
    authorization.add(TEAM_ID, JsonNull.INSTANCE);
    authorization.addProperty("user_id", "UBOT");
    authorization.addProperty("is_bot", true);
    authorization.addProperty(IS_ENTERPRISE_INSTALL, true);
    var authorizations = new JsonArray();
    authorizations.add(authorization);
    return authorizations;
  }

  private boolean organizationWide() {
    return sender.enterpriseId() != null;
  }

  private SlackReply interaction(JsonObject payload) {
    var complete = new JsonObject();
    var user = id(sender.userId());
    // Slack calls it one or the other, depending on the type
    user.addProperty("name", sender.userName());
    user.addProperty("username", sender.userName());
    complete.add("user", user);
    if (organizationWide()) {
      user.addProperty(TEAM_ID, sender.teamId());
      complete.add("team", JsonNull.INSTANCE);
      complete.add("enterprise", id(sender.enterpriseId()));
      complete.addProperty(IS_ENTERPRISE_INSTALL, true);
    } else {
      complete.add("team", id(sender.teamId()));
    }
    complete.addProperty("trigger_id", TRIGGER_ID);
    complete.addProperty("response_url", responseUrl);
    payload.asMap().forEach(complete::add);
    return transport.send(RequestType.INTERACTION, complete);
  }

  private JsonObject textEvent(String type, String text) {
    var event = payload(type);
    event.addProperty(TEXT, text);
    event.addProperty(CHANNEL, sender.channelId());
    event.addProperty("user", sender.userId());
    event.addProperty("ts", TIMESTAMP);
    return event;
  }

  private static JsonObject payload(String type) {
    var payload = new JsonObject();
    payload.addProperty(TYPE, type);
    return payload;
  }

  private static JsonObject id(String id) {
    var part = new JsonObject();
    part.addProperty("id", id);
    return part;
  }

  private static JsonObject object(String json) {
    return JsonParser.parseString(json).getAsJsonObject();
  }
}
