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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.TestContextManager;

import com.slack.api.bolt.App;
import com.slack.api.methods.MethodsClient;

/** Runs test classes that are not tests themselves, since some of them have to fail. */
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class MockSlackListenerIT {

  @Configuration(proxyBeanMethods = false)
  @EnableAutoConfiguration
  static class Application {}

  @SpringBootTest(
      classes = Application.class,
      webEnvironment = WebEnvironment.RANDOM_PORT,
      properties = {"slack.bot-token=xoxb-1", "slack.signing-secret=secret"})
  abstract static class Sample {
    @Autowired App app;
  }

  @AutoConfigureMockSlack(manifest = "src/test/resources/manifest.json")
  static class WithManifest extends Sample {}

  @AutoConfigureMockSlack(manifest = "missing.json")
  static class WithMissingManifest extends Sample {}

  @AutoConfigureMockSlack
  static class WithoutManifest extends Sample {}

  @FunctionalInterface
  private interface Calls {
    void make(MethodsClient slack) throws Exception;
  }

  private static void run(Class<? extends Sample> testClass, String token, Calls calls)
      throws Exception {
    var manager = new TestContextManager(testClass);
    var test = testClass.getDeclaredConstructor().newInstance();
    var method = Object.class.getMethod("toString");
    manager.prepareTestInstance(test);
    manager.beforeTestMethod(test, method);
    calls.make(test.app.slack().methods(token));
    manager.afterTestMethod(test, method, null);
  }

  private static void postMessage(MethodsClient slack) throws Exception {
    slack.chatPostMessage(request -> request.channel("C1").text("Hello"));
  }

  private static void react(MethodsClient slack) throws Exception {
    slack.reactionsAdd(request -> request.channel("C1").name("wave").timestamp("1.2"));
  }

  @Test
  void a_call_with_a_scope_or_without_the_need_for_one_passes() {
    assertThatCode(
            () ->
                run(
                    WithManifest.class,
                    "xoxb-1",
                    slack -> {
                      postMessage(slack);
                      slack.viewsOpen(request -> request.triggerId("1").viewAsString("{}"));
                    }))
        .doesNotThrowAnyException();
  }

  @Test
  void every_method_without_a_scope_fails_the_test_once() {
    Calls calls =
        slack -> {
          react(slack);
          react(slack);
          slack.conversationsList(request -> request);
        };

    assertThatThrownBy(() -> run(WithManifest.class, "xoxb-1", calls))
        .isInstanceOf(AssertionError.class)
        .hasMessage(
            """
            The application called reactions.add, which needs the scope reactions:write, but the \
            manifest's oauth_config.scopes.bot has only chat:write
            The application called conversations.list, which needs the scope groups:read or \
            im:read or mpim:read or channels:read, but the manifest's oauth_config.scopes.bot has \
            only chat:write""");
  }

  @ParameterizedTest
  @ValueSource(strings = {"xoxp-1", "xoxe.xoxp-1"})
  void a_call_for_a_user_needs_a_scope_for_users(String token) {
    assertThatThrownBy(() -> run(WithManifest.class, token, MockSlackListenerIT::postMessage))
        .isInstanceOf(AssertionError.class)
        .hasMessageEndingWith("but the manifest's oauth_config.scopes.user has none");
  }

  @Test
  void a_call_without_a_token_counts_as_the_bots() {
    var call = new SlackApiCall("chat.postMessage", null, Map.of());

    assertThat(SlackManifest.parse("{}").missingScopes(List.of(call)))
        .singleElement()
        .asString()
        .endsWith("but the manifest's oauth_config.scopes.bot has none");
  }

  @Test
  void a_missing_manifest_fails_the_test() {
    assertThatThrownBy(
            () -> run(WithMissingManifest.class, "xoxb-1", MockSlackListenerIT::postMessage))
        .isInstanceOf(AssertionError.class)
        .hasMessageEndingWith(
            "missing.json does not exist. A test with SlackManifest.read(...).problems(context)"
                + " writes it.");
  }

  @Test
  void nothing_is_checked_unless_the_test_names_a_manifest() {
    assertThatCode(() -> run(WithoutManifest.class, "xoxb-1", MockSlackListenerIT::react))
        .doesNotThrowAnyException();
  }
}
