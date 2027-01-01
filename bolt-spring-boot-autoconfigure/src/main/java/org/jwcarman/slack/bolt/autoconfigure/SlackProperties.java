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
package org.jwcarman.slack.bolt.autoconfigure;

import java.util.regex.Pattern;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.StringUtils;

/**
 * Configuration properties for the Slack Bolt integration, bound from {@code slack.*} in the
 * application's configuration.
 *
 * @param appToken the app-level token, which selects Socket Mode instead of HTTP
 * @param botToken the bot token, which selects single-team mode
 * @param signingSecret the secret that verifies that requests come from Slack, over HTTP
 * @param clientId the app's client ID, which selects OAuth mode together with the client secret
 * @param clientSecret the app's client secret
 * @param eventsPath the servlet path for events, commands and interactivity, over HTTP
 * @param acknowledgeUnhandledEvents whether Slack gets status 200 for an event that no handler
 *     matches, as it asks for. Otherwise it gets 404 and sends the event again.
 * @param socketMode how the app handles requests, in Socket Mode
 * @param oauth how workspaces install the app, in OAuth mode
 */
@ConfigurationProperties("slack")
public record SlackProperties(
    String appToken,
    String botToken,
    String signingSecret,
    String clientId,
    String clientSecret,
    @DefaultValue(DEFAULT_EVENTS_PATH) String eventsPath,
    @DefaultValue("true") boolean acknowledgeUnhandledEvents,
    @DefaultValue SocketMode socketMode,
    @DefaultValue Oauth oauth) {

  /** Default path for the Slack events endpoint. */
  public static final String DEFAULT_EVENTS_PATH = "/slack/events";

  /** Default path for the OAuth installation page. */
  public static final String DEFAULT_OAUTH_INSTALL_PATH = "/slack/install";

  /** Default path for the OAuth redirect URI callback. */
  public static final String DEFAULT_OAUTH_REDIRECT_URI_PATH = "/slack/oauth_redirect";

  // Binding keeps a placeholder that it cannot resolve as the value
  private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{[^{}]+}");

  /** Checks that the credentials have their values. */
  public SlackProperties {
    requireResolved("slack.app-token", appToken);
    requireResolved("slack.bot-token", botToken);
    requireResolved("slack.signing-secret", signingSecret);
    requireResolved("slack.client-id", clientId);
    requireResolved("slack.client-secret", clientSecret);
  }

  private static void requireResolved(String property, String value) {
    if (value == null) {
      return;
    }
    var placeholder = PLACEHOLDER.matcher(value);
    if (placeholder.find()) {
      throw new IllegalArgumentException(
          "%s needs %s, which is not set. Set it as an environment variable or property."
              .formatted(property, placeholder.group()));
    }
  }

  /** Whether Slack's requests arrive through a WebSocket that the application opens. */
  boolean usesSocketMode() {
    return StringUtils.hasText(appToken);
  }

  /** Leaves out the credentials, so that they don't end up in a log. */
  @Override
  public String toString() {
    return "SlackProperties[socketMode=%s, eventsPath=%s, oauth=%s]"
        .formatted(usesSocketMode(), eventsPath, oauth);
  }

  /**
   * How the app handles requests in Socket Mode, bound from {@code slack.socket-mode.*}.
   *
   * @param concurrency how many requests to handle at the same time
   */
  public record SocketMode(@DefaultValue("10") int concurrency) {

    /** Checks the values. */
    public SocketMode {
      if (concurrency < 1) {
        throw new IllegalArgumentException("slack.socket-mode.concurrency must be at least 1");
      }
    }
  }

  /**
   * How workspaces install the app, bound from {@code slack.oauth.*}.
   *
   * @param scope the bot token scopes to request, comma-separated
   * @param userScope the user token scopes to request, comma-separated
   * @param installPath the servlet path that starts an installation
   * @param redirectUriPath the servlet path that Slack returns to
   * @param completionUrl where to go after an installation
   * @param cancellationUrl where to go after a cancelled one
   */
  public record Oauth(
      String scope,
      String userScope,
      @DefaultValue(DEFAULT_OAUTH_INSTALL_PATH) String installPath,
      @DefaultValue(DEFAULT_OAUTH_REDIRECT_URI_PATH) String redirectUriPath,
      String completionUrl,
      String cancellationUrl) {}
}
