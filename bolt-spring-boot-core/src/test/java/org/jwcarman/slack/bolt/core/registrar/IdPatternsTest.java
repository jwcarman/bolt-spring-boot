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
package org.jwcarman.slack.bolt.core.registrar;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.PatternSyntaxException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.jwcarman.slack.bolt.annotation.BlockAction;
import org.jwcarman.slack.bolt.annotation.SlackController;
import org.jwcarman.slack.bolt.annotation.SlashCommand;
import org.jwcarman.slack.bolt.annotation.bind.ActionValue;
import org.jwcarman.slack.bolt.core.TestRequests;
import org.jwcarman.slack.bolt.core.method.MethodBindingFactory;
import org.jwcarman.slack.bolt.core.parameter.ParameterBindingFactory;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.convert.support.DefaultConversionService;
import org.springframework.core.env.MapPropertySource;

import com.slack.api.bolt.App;
import com.slack.api.bolt.AppConfig;
import com.slack.api.bolt.request.builtin.BlockActionRequest;

/** Handlers for the IDs that match a pattern. */
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class IdPatternsTest {

  private static final List<String> CALLS = new ArrayList<>();

  @BeforeEach
  void forget_earlier_calls() {
    CALLS.clear();
  }

  @SlackController
  static class Decisions {
    @BlockAction(pattern = "approve-.*|accept-.*")
    void approve(@ActionValue String request) {
      CALLS.add("approve " + request);
    }

    @BlockAction(pattern = "re(j)ect-\\1.*")
    void reject(@ActionValue String request) {
      CALLS.add("reject " + request);
    }

    @BlockAction("approve-all")
    void approveAll() {
      CALLS.add("approve all");
    }

    @BlockAction("accept-all")
    void acceptAll() {
      CALLS.add("accept all");
    }
  }

  @ParameterizedTest
  @CsvSource({
    "approve-1, approve 7",
    "accept-1, approve 7",
    "reject-j1, reject 7",
    "approve-all, approve all",
    "accept-all, accept all",
    "approve-all-of-them, approve 7"
  })
  void the_handler_for_the_exact_id_goes_first(String actionId, String call) throws Exception {
    var response = app(Decisions.class).run(click(actionId));
    var calls = List.copyOf(CALLS);

    assertThat(response.getStatusCode()).isEqualTo(200);
    assertThat(calls).containsExactly(call);
  }

  @ParameterizedTest
  @ValueSource(strings = {"approve", "please-approve-1", "reject-1"})
  void the_whole_id_has_to_match(String actionId) throws Exception {
    var response = app(Decisions.class).run(click(actionId));

    assertThat(response.getStatusCode()).isEqualTo(404);
    assertThat(CALLS).isEmpty();
  }

  @SlackController
  static class WithComment {
    @BlockAction(pattern = "(?x) approve-.* # every approval")
    void approve() {
      CALLS.add("approve");
    }

    @BlockAction("approve-all")
    void approveAll() {
      CALLS.add("approve all");
    }
  }

  @ParameterizedTest
  @CsvSource({"approve-1, approve", "approve-all, approve all"})
  void a_pattern_can_have_a_comment(String actionId, String call) throws Exception {
    app(WithComment.class).run(click(actionId));
    var calls = List.copyOf(CALLS);

    assertThat(calls).containsExactly(call);
  }

  @SlackController
  static class Overlapping {
    @BlockAction(pattern = "approve-.*")
    void approve() {
      CALLS.add("approve");
    }

    @BlockAction(pattern = ".*-invoice")
    void invoice() {
      CALLS.add("invoice");
    }
  }

  @Test
  void two_patterns_for_the_same_id_are_an_error() {
    var app = app(Overlapping.class);
    var request = click("approve-invoice");

    assertThatThrownBy(() -> app.run(request))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContainingAll("@BlockAction", "approve-invoice", "approve()", "invoice()");
    assertThat(CALLS).isEmpty();
  }

  @Test
  void overlapping_patterns_still_handle_the_ids_only_one_of_them_matches() throws Exception {
    var app = app(Overlapping.class);

    app.run(click("approve-order"));
    app.run(click("pay-invoice"));

    assertThat(CALLS).containsExactly("approve", "invoice");
  }

  @SlackController
  static class Placeholder {
    @SlashCommand(pattern = "/${app.id:dev}-.*")
    void command() {
      CALLS.add("command");
    }
  }

  @Test
  void placeholders_are_resolved() throws Exception {
    app(Placeholder.class).run(TestRequests.slashCommand("command=/test-deploy"));

    assertThat(CALLS).containsExactly("command");
  }

  @SlackController
  static class SamePattern {
    @SlashCommand(pattern = "/a.*")
    void first() {
      CALLS.add("first");
    }

    @SlashCommand(pattern = "/a.*")
    void second() {
      CALLS.add("second");
    }
  }

  @Test
  void the_same_pattern_twice_stops_startup() {
    assertThatThrownBy(() -> app(SamePattern.class))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("@SlashCommand(pattern = \"/a.*\") has two handlers");
  }

  @SlackController
  static class Neither {
    @SlashCommand
    void command() {
      CALLS.add("command");
    }
  }

  @SlackController
  static class Both {
    @SlashCommand(value = "/a", pattern = "/a.*")
    void command() {
      CALLS.add("command");
    }
  }

  @ParameterizedTest
  @ValueSource(classes = {Neither.class, Both.class})
  void an_annotation_needs_either_an_id_or_a_pattern(Class<?> controller) {
    assertThatThrownBy(() -> app(controller))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("needs either a value or a pattern");
  }

  @SlackController
  static class Invalid {
    @SlashCommand(pattern = "/a(")
    void command() {
      CALLS.add("command");
    }
  }

  @Test
  void an_invalid_pattern_stops_startup() {
    assertThatThrownBy(() -> app(Invalid.class)).isInstanceOf(PatternSyntaxException.class);
  }

  private static BlockActionRequest click(String actionId) {
    return TestRequests.blockAction(
        """
        {"type":"block_actions","user":{"id":"U1"},"actions":[{"action_id":"%s","value":"7"}]}"""
            .formatted(actionId));
  }

  private static App app(Class<?> controller) {
    var app =
        new App(
            AppConfig.builder().singleTeamBotToken("xoxb-test").signingSecret("test").build(),
            new ArrayList<>());
    try (var context = new AnnotationConfigApplicationContext()) {
      context
          .getEnvironment()
          .getPropertySources()
          .addFirst(new MapPropertySource("test", Map.of("app.id", "test")));
      context.register(controller);
      context.refresh();
      new AnnotationDrivenAppCustomizer(
              context,
              new MethodBindingFactory(
                  new ParameterBindingFactory(DefaultConversionService.getSharedInstance())),
              Runnable::run)
          .customize(app);
    }
    return app;
  }
}
