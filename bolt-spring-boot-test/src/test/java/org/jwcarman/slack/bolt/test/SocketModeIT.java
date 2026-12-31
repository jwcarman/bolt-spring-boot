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

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.jwcarman.slack.bolt.annotation.BlockAction;
import org.jwcarman.slack.bolt.annotation.Event;
import org.jwcarman.slack.bolt.annotation.SlackController;
import org.jwcarman.slack.bolt.annotation.SlashCommand;
import org.jwcarman.slack.bolt.annotation.bind.ActionValue;
import org.jwcarman.slack.bolt.annotation.bind.UserId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;

import com.slack.api.Slack;
import com.slack.api.SlackConfig;
import com.slack.api.bolt.AppConfig;
import com.slack.api.bolt.context.builtin.ActionContext;
import com.slack.api.bolt.context.builtin.EventContext;
import com.slack.api.methods.SlackApiException;
import com.slack.api.model.event.AppMentionEvent;

/** An application without a web server that connects to the mock. */
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class SocketModeIT {

  @Configuration(proxyBeanMethods = false)
  @EnableAutoConfiguration
  @AutoConfigureMockSlack
  static class Application {
    @Bean
    Handlers handlers() {
      return new Handlers();
    }
  }

  @SlackController
  static class Handlers {
    record Status(String state) {}

    @SlashCommand("/hello")
    String hello(@UserId String user) {
      return "Hello, " + user;
    }

    private final CountDownLatch slowStarted = new CountDownLatch(1);
    private final CountDownLatch closing = new CountDownLatch(1);

    @SlashCommand("/slow")
    String slow() throws InterruptedException {
      slowStarted.countDown();
      closing.await();
      return "done";
    }

    @EventListener(ContextClosedEvent.class)
    void closing() {
      closing.countDown();
    }

    @BlockAction("status")
    Status status() {
      return new Status("fine");
    }

    @BlockAction("respond")
    void respond(@ActionValue String value, ActionContext context) throws IOException {
      context.respond(value);
    }

    @Event(AppMentionEvent.class)
    void mention(EventContext context) throws IOException, SlackApiException {
      context.say("yes?");
    }
  }

  /** Calls the mock that a test has prepared before the application starts. */
  @Configuration(proxyBeanMethods = false)
  @EnableAutoConfiguration
  static class WithPreparedMock {
    @Bean
    AppConfig appConfig(@Value("${mock.url}") String url) {
      var client = new SlackConfig();
      client.setMethodsEndpointUrlPrefix(url);
      return AppConfig.builder()
          .slack(Slack.getInstance(client))
          .singleTeamBotToken("xoxb-test")
          .build();
    }
  }

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner()
          .withPropertyValues("slack.app-token=xapp-test", "slack.bot-token=xoxb-test");

  @Test
  void requests_and_replies_go_through_the_connection() {
    runner
        .withUserConfiguration(Application.class)
        .run(
            context -> {
              var sender = context.getBean(SlackSender.class);
              var slack = context.getBean(MockSlack.class);

              assertThat(sender.command("/hello"))
                  .isEqualTo(new SlackReply(200, "{\"text\":\"Hello, U1\"}"));
              assertThat(sender.clickButton("status", "x"))
                  .isEqualTo(new SlackReply(200, "{\"state\":\"fine\"}"));
              assertThat(sender.clickButton("respond", "tea")).isEqualTo(new SlackReply(200, ""));
              assertThat(sender.mention("hi").status()).isEqualTo(200);
              assertThat(slack.calls())
                  .extracting(SlackApiCall::method)
                  .containsExactly(MockSlack.RESPONSE_URL, "chat.postMessage");
            });
  }

  @Test
  void a_request_that_nobody_handles_gets_no_reply() {
    runner
        .withUserConfiguration(Application.class)
        .run(
            context ->
                assertThat(context.getBean(SlackSender.class).command("/unknown"))
                    .isEqualTo(new SlackReply(504, "")));
  }

  @Test
  void the_connection_ends_with_the_application() throws Exception {
    try (var slack = new MockSlack()) {
      connectingTo(slack).run(context -> assertThat(slack.isConnected()).isTrue());

      await().untilAsserted(() -> assertThat(slack.isConnected()).isFalse());
    }
  }

  @Test
  void the_application_does_not_start_with_a_wrong_token() throws Exception {
    try (var slack = new MockSlack()) {
      slack.answer("apps.connections.open", "{\"ok\": false, \"error\": \"invalid_auth\"}");

      connectingTo(slack)
          .run(
              context ->
                  assertThat(context)
                      .getFailure()
                      .rootCause()
                      .hasMessageContaining("invalid_auth"));
    }
  }

  @Test
  void the_application_does_not_start_when_the_WebSocket_does_not_open() throws Exception {
    try (var slack = new MockSlack()) {
      slack.answer("apps.connections.open", "{\"ok\": true, \"url\": \"ws://localhost:1\"}");

      connectingTo(slack)
          .run(
              context ->
                  assertThat(context)
                      .getFailure()
                      .rootCause()
                      .hasMessageContaining("did not open"));
    }
  }

  @Test
  void a_running_handler_replies_before_the_application_stops() throws Exception {
    var reply = new CompletableFuture<SlackReply>();
    runner
        .withUserConfiguration(Application.class)
        .run(
            context -> {
              var sender = context.getBean(SlackSender.class);
              reply.completeAsync(() -> sender.command("/slow"));
              assertThat(context.getBean(Handlers.class).slowStarted.await(5, SECONDS)).isTrue();
            });

    assertThat(reply.get(5, SECONDS)).isEqualTo(new SlackReply(200, "{\"text\":\"done\"}"));
  }

  @Test
  void HTTP_does_not_connect_even_when_the_context_is_started_explicitly() throws Exception {
    try (var slack = new MockSlack()) {
      new ApplicationContextRunner()
          .withUserConfiguration(WithPreparedMock.class)
          .withPropertyValues("slack.signing-secret=secret", "mock.url=" + slack.url())
          .run(
              context -> {
                ((ConfigurableApplicationContext) context).start();

                assertThat(slack.isConnected()).isFalse();
              });
    }
  }

  private ApplicationContextRunner connectingTo(MockSlack slack) {
    return runner
        .withUserConfiguration(WithPreparedMock.class)
        .withPropertyValues("mock.url=" + slack.url());
  }
}
