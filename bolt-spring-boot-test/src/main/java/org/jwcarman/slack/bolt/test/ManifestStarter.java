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

import java.math.BigInteger;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

import org.jwcarman.slack.bolt.annotation.Function;
import org.jwcarman.slack.bolt.annotation.GlobalShortcut;
import org.jwcarman.slack.bolt.annotation.MessageShortcut;
import org.jwcarman.slack.bolt.annotation.SlashCommand;
import org.jwcarman.slack.bolt.autoconfigure.SlackProperties;
import org.jwcarman.slack.bolt.test.SlackHandlers.IdHandler;
import org.springframework.core.ResolvableType;
import org.springframework.core.env.Environment;
import org.springframework.util.ClassUtils;
import org.springframework.util.StringUtils;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.slack.api.model.event.FunctionExecutedEvent;

/**
 * Writes a manifest, or a part of one, for an application's handlers. What the code does not say
 * becomes a placeholder.
 */
final class ManifestStarter {

  /** In angle brackets, so that nobody's own text looks like it. */
  private static final String TODO = "<TODO>";

  private static final String MESSAGES =
      todo("message.channels, message.groups, message.im or message.mpim");

  /** Slack's limit. */
  private static final int LONGEST_SHORTCUT_NAME = 24;

  private static final String DESCRIPTION = "description";

  /** Without escapes for characters such as the apostrophe. */
  private static final Gson GSON =
      new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

  private static final Set<Class<?>> INTEGERS =
      Set.of(Byte.class, Short.class, Integer.class, Long.class, BigInteger.class);

  private final SlackHandlers handlers;
  private final Environment environment;

  ManifestStarter(SlackHandlers handlers, Environment environment) {
    this.handlers = handlers;
    this.environment = environment;
  }

  boolean usesSocketMode() {
    return hasText("slack.app-token");
  }

  private static String todo(String hint) {
    return "<TODO: " + hint + ">";
  }

  /** Whether a text has a placeholder that nobody has replaced yet. */
  static boolean isTodo(String text) {
    return text.contains("<TODO");
  }

  private boolean hasText(String property) {
    return StringUtils.hasText(environment.getProperty(property));
  }

  static String write(JsonElement json) {
    return GSON.toJson(json);
  }

  JsonObject manifest() {
    var version = new JsonObject();
    version.addProperty("major_version", 2);
    version.addProperty("minor_version", 1);

    var name = Optional.ofNullable(environment.getProperty("spring.application.name")).orElse(TODO);
    var information = new JsonObject();
    information.addProperty("name", name);

    var functions = new JsonObject();
    handlers
        .withIds(Function.class)
        .forEach(handler -> functions.add(idOf(handler), function(handler)));

    var manifest = new JsonObject();
    manifest.add("_metadata", version);
    manifest.add("display_information", information);
    manifest.add("features", features(name));
    manifest.add("oauth_config", oauthConfig());
    manifest.add("settings", settings(functions.isEmpty()));
    addUnlessEmpty(manifest, "functions", functions);
    return manifest;
  }

  private JsonObject features(String name) {
    var bot = new JsonObject();
    bot.addProperty("display_name", name);
    bot.addProperty("always_online", false);

    var shortcuts = new JsonArray();
    handlers
        .withIds(GlobalShortcut.class)
        .forEach(handler -> shortcuts.add(shortcut("global", handler)));
    handlers
        .withIds(MessageShortcut.class)
        .forEach(handler -> shortcuts.add(shortcut(SlackHandlers.MESSAGE, handler)));
    var commands = new JsonArray();
    handlers.withIds(SlashCommand.class).forEach(handler -> commands.add(command(handler)));

    var features = new JsonObject();
    features.add("bot_user", bot);
    addUnlessEmpty(features, "shortcuts", shortcuts);
    addUnlessEmpty(features, "slash_commands", commands);
    return features;
  }

  JsonObject command(IdHandler handler) {
    var command = new JsonObject();
    command.addProperty("command", idOf(handler));
    addRequestUrl(command, "url");
    command.addProperty(DESCRIPTION, TODO);
    return command;
  }

  JsonObject shortcut(String type, IdHandler handler) {
    var id = idOf(handler);
    var shortcut = new JsonObject();
    shortcut.addProperty("name", shortcutName(id));
    shortcut.addProperty("type", type);
    shortcut.addProperty("callback_id", id);
    shortcut.addProperty(DESCRIPTION, TODO);
    return shortcut;
  }

  /** In the format of version 2. */
  JsonObject function(IdHandler handler) {
    var signature = FunctionSignature.of(handler.method());
    var outputs = parameters(signature.outputs());
    if (signature.hasUnknownOutputs()) {
      outputs.getAsJsonObject("properties").add(TODO, parameter(TODO, "string"));
    }
    var function = new JsonObject();
    function.addProperty("title", title(idOf(handler)));
    function.addProperty(DESCRIPTION, TODO);
    function.add(ManifestFunction.INPUTS, parameters(signature.inputs()));
    function.add(ManifestFunction.OUTPUTS, outputs);
    return function;
  }

  private static JsonObject parameters(List<FunctionSignature.Parameter> parameters) {
    var properties = new JsonObject();
    var required = new JsonArray();
    for (var parameter : parameters) {
      // the last spelling is the one in snake case, or the only one
      var name = parameter.name().spellings().getLast();
      var property = parameter(title(name), typeOf(parameter.type()));
      if (isArray(parameter.type())) {
        var items = new JsonObject();
        items.addProperty("type", typeOf(elementOf(parameter.type())));
        property.add("items", items);
      }
      properties.add(name, property);
      required.add(name);
    }
    var object = new JsonObject();
    object.add("properties", properties);
    object.add("required", required);
    return object;
  }

  private static JsonObject parameter(String title, String type) {
    var parameter = new JsonObject();
    parameter.addProperty("type", type);
    parameter.addProperty("title", title);
    parameter.addProperty(DESCRIPTION, title);
    return parameter;
  }

  private static boolean isArray(ResolvableType type) {
    return type.isArray() || Collection.class.isAssignableFrom(type.toClass());
  }

  private static ResolvableType elementOf(ResolvableType type) {
    return type.isArray() ? type.getComponentType() : type.asCollection().getGeneric();
  }

  private static String typeOf(ResolvableType type) {
    var javaType = ClassUtils.resolvePrimitiveIfNecessary(type.toClass());
    if (isArray(type)) {
      return "array";
    }
    if (INTEGERS.contains(javaType)) {
      return "integer";
    }
    if (Number.class.isAssignableFrom(javaType)) {
      return "number";
    }
    if (Map.class.isAssignableFrom(javaType)) {
      return "object";
    }
    return Map.of(
            Boolean.class, "boolean",
            LocalDate.class, "slack#/types/date",
            Instant.class, "slack#/types/timestamp")
        .getOrDefault(javaType, "string");
  }

  private JsonObject oauthConfig() {
    var bot = new JsonArray();
    scopes().forEach(bot::add);
    var scopes = new JsonObject();
    scopes.add("bot", bot);

    var config = new JsonObject();
    if (hasText("slack.client-id")) {
      var urls = new JsonArray();
      urls.add(
          url("slack.oauth.redirect-uri-path", SlackProperties.DEFAULT_OAUTH_REDIRECT_URI_PATH));
      config.add("redirect_urls", urls);
    }
    config.add("scopes", scopes);
    return config;
  }

  private Set<String> scopes() {
    var scopes = new TreeSet<String>();
    for (var event : handlers.events().keySet()) {
      if (SlackHandlers.MESSAGE.equals(event)) {
        scopes.add(todo("channels:history, groups:history, im:history or mpim:history"));
      } else {
        SlackScopes.ofEvent(event).stream().limit(1).forEach(scopes::add);
      }
    }
    if (List.of(SlashCommand.class, GlobalShortcut.class, MessageShortcut.class).stream()
        .anyMatch(type -> !handlers.withIds(type).isEmpty())) {
      scopes.add("commands");
    }
    return scopes;
  }

  private JsonObject settings(boolean withoutFunctions) {
    var settings = new JsonObject();
    var events = new ArrayList<>(handlers.events().keySet());
    events.replaceAll(event -> SlackHandlers.MESSAGE.equals(event) ? MESSAGES : event);
    if (!withoutFunctions && !events.contains(FunctionExecutedEvent.TYPE_NAME)) {
      events.add(FunctionExecutedEvent.TYPE_NAME);
    }
    if (!events.isEmpty()) {
      var subscriptions = new JsonObject();
      addRequestUrl(subscriptions, "request_url");
      var names = new JsonArray();
      events.forEach(names::add);
      subscriptions.add("bot_events", names);
      settings.add("event_subscriptions", subscriptions);
    }
    if (handlers.interaction().isPresent()) {
      var interactivity = new JsonObject();
      interactivity.addProperty("is_enabled", true);
      addRequestUrl(interactivity, "request_url");
      if (handlers.hasSuggestions()) {
        addRequestUrl(interactivity, "message_menu_options_url");
      }
      settings.add("interactivity", interactivity);
    }
    settings.addProperty("org_deploy_enabled", !withoutFunctions);
    settings.addProperty("socket_mode_enabled", usesSocketMode());
    settings.addProperty("token_rotation_enabled", false);
    if (!withoutFunctions) {
      settings.addProperty("function_runtime", "remote");
    }
    return settings;
  }

  /** In Socket Mode, Slack needs no URL. */
  private void addRequestUrl(JsonObject object, String name) {
    if (!usesSocketMode()) {
      object.addProperty(name, url("slack.events-path", SlackProperties.DEFAULT_EVENTS_PATH));
    }
  }

  private String url(String property, String defaultPath) {
    return "https://"
        + TODO
        + environment.getProperty("server.servlet.context-path", "")
        + environment.getProperty(property, defaultPath);
  }

  static String idOf(IdHandler handler) {
    return handler.hasPattern() ? todo("one that matches " + handler.pattern()) : handler.value();
  }

  /** {@code create-ticket} becomes {@code Create ticket}. */
  private static String title(String id) {
    return isTodo(id) ? TODO : StringUtils.capitalize(words(id));
  }

  private static String shortcutName(String id) {
    return words(id).length() > LONGEST_SHORTCUT_NAME && !isTodo(id)
        ? todo("at most " + LONGEST_SHORTCUT_NAME + " characters")
        : title(id);
  }

  private static String words(String id) {
    return id.replaceAll("[-_]+", " ");
  }

  private static void addUnlessEmpty(JsonObject object, String name, JsonArray value) {
    if (!value.isEmpty()) {
      object.add(name, value);
    }
  }

  private static void addUnlessEmpty(JsonObject object, String name, JsonObject value) {
    if (!value.isEmpty()) {
      object.add(name, value);
    }
  }
}
