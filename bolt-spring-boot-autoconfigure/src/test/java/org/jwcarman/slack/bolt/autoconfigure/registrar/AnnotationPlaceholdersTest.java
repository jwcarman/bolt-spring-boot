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
package org.jwcarman.slack.bolt.autoconfigure.registrar;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.jwcarman.slack.bolt.autoconfigure.annotations.AttachmentAction;
import org.jwcarman.slack.bolt.autoconfigure.annotations.BlockAction;
import org.jwcarman.slack.bolt.autoconfigure.annotations.BlockSuggestion;
import org.jwcarman.slack.bolt.autoconfigure.annotations.DialogCancellation;
import org.jwcarman.slack.bolt.autoconfigure.annotations.DialogSubmission;
import org.jwcarman.slack.bolt.autoconfigure.annotations.DialogSuggestion;
import org.jwcarman.slack.bolt.autoconfigure.annotations.GlobalShortcut;
import org.jwcarman.slack.bolt.autoconfigure.annotations.Message;
import org.jwcarman.slack.bolt.autoconfigure.annotations.MessageShortcut;
import org.jwcarman.slack.bolt.autoconfigure.annotations.SlackController;
import org.jwcarman.slack.bolt.autoconfigure.annotations.SlashCommand;
import org.jwcarman.slack.bolt.autoconfigure.annotations.ViewClosed;
import org.jwcarman.slack.bolt.autoconfigure.annotations.ViewSubmission;
import org.jwcarman.slack.bolt.autoconfigure.method.MethodBindingFactory;
import org.jwcarman.slack.bolt.autoconfigure.parameter.ParameterBindingFactory;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.convert.support.DefaultConversionService;
import org.springframework.core.env.MapPropertySource;
import org.springframework.test.util.ReflectionTestUtils;

import com.slack.api.bolt.App;
import com.slack.api.bolt.AppConfig;
import com.slack.api.bolt.handler.BoltEventHandler;
import com.slack.api.model.event.MessageEvent;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class AnnotationPlaceholdersTest {

  @SlackController
  static class PlaceholderHandlers {
    @SlashCommand("${app.id:/fallback}")
    @BlockAction("${app.id:/fallback}")
    @BlockSuggestion("${app.id:/fallback}")
    @GlobalShortcut("${app.id:/fallback}")
    @MessageShortcut("${app.id:/fallback}")
    @ViewSubmission("${app.id:/fallback}")
    @ViewClosed("${app.id:/fallback}")
    @DialogSubmission("${app.id:/fallback}")
    @DialogSuggestion("${app.id:/fallback}")
    @DialogCancellation("${app.id:/fallback}")
    @AttachmentAction("${app.id:/fallback}")
    public void handle() {
      // Only its registration matters.
    }
  }

  @SlackController
  static class RequiredPropertyHandler {
    @SlashCommand("${app.id}")
    public void handle() {
      // Only its registration matters.
    }
  }

  @SlackController
  static class PartialPlaceholderHandler {
    @SlashCommand("/${app.id}-deploy")
    public void handle() {
      // Only its registration matters.
    }
  }

  @SlackController
  static class MessageHandler {
    @Message("^${app.id:ticket} \\d{2}$")
    public void handle() {
      // Only its registration matters.
    }
  }

  @Nested
  class Every_annotation_with_a_string_value {

    @ParameterizedTest
    @ValueSource(
        strings = {
          "slashCommandHandlers",
          "blockActionHandlers",
          "blockSuggestionHandlers",
          "globalShortcutHandlers",
          "messageShortcutHandlers",
          "viewSubmissionHandlers",
          "viewClosedHandlers",
          "dialogSubmissionHandlers",
          "dialogSuggestionHandlers",
          "dialogCancellationHandlers",
          "attachmentActionHandlers"
        })
    void uses_the_property(String handlers) {
      var app = customize(PlaceholderHandlers.class, Map.of("app.id", "/configured"));

      assertThat(registered(app, handlers))
          .singleElement()
          .satisfies(
              pattern -> {
                assertThat("/configured").matches(pattern);
                assertThat("/fallback").doesNotMatch(pattern);
              });
    }
  }

  @Nested
  class When_the_property_is_missing {

    @Test
    void uses_the_default() {
      var app = customize(PlaceholderHandlers.class, Map.of());

      assertThat(registered(app, "slashCommandHandlers"))
          .singleElement()
          .satisfies(pattern -> assertThat("/fallback").matches(pattern));
    }

    @Test
    void fails_at_startup_when_there_is_no_default() {
      Map<String, Object> properties = Map.of();

      assertThatThrownBy(() -> customize(RequiredPropertyHandler.class, properties))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("app.id");
    }
  }

  @Nested
  class When_the_placeholder_is_part_of_the_value {

    @Test
    void keeps_the_text_around_it() {
      var app = customize(PartialPlaceholderHandler.class, Map.of("app.id", "dev"));

      assertThat(registered(app, "slashCommandHandlers"))
          .singleElement()
          .satisfies(pattern -> assertThat("/dev-deploy").matches(pattern));
    }
  }

  @Nested
  class A_message_pattern {

    @Test
    void is_resolved_before_it_is_compiled() {
      var app = customize(MessageHandler.class, Map.of("app.id", "(bug|issue)"));

      assertThat(app.messagePatterns)
          .singleElement()
          .satisfies(
              pattern -> {
                assertThat("bug 42").matches(pattern);
                assertThat("issue 42").matches(pattern);
                assertThat("bug 4").doesNotMatch(pattern);
                assertThat("ticket 42").doesNotMatch(pattern);
              });
    }
  }

  /** Records message patterns, which Bolt otherwise keeps inside the handler it wraps. */
  private static final class RecordingApp extends App {
    private final List<Pattern> messagePatterns = new ArrayList<>();

    private RecordingApp() {
      super(AppConfig.builder().singleTeamBotToken("xoxb-test").signingSecret("test").build());
    }

    @Override
    public App message(Pattern pattern, BoltEventHandler<MessageEvent> handler) {
      messagePatterns.add(pattern);
      return super.message(pattern, handler);
    }
  }

  private static RecordingApp customize(Class<?> controller, Map<String, Object> properties) {
    try (var context = new AnnotationConfigApplicationContext()) {
      context
          .getEnvironment()
          .getPropertySources()
          .addFirst(new MapPropertySource("test", properties));
      context.registerBean(controller);
      context.refresh();
      var bindings =
          new MethodBindingFactory(
              new ParameterBindingFactory(DefaultConversionService.getSharedInstance()));
      var app = new RecordingApp();
      new AnnotationDrivenAppCustomizer(context, bindings).customize(app);
      return app;
    }
  }

  /** The patterns of the handlers in one of Bolt's maps, which have no accessors. */
  private static List<Pattern> registered(App app, String handlers) {
    var registered = (Map<?, ?>) ReflectionTestUtils.getField(app, handlers);
    return registered.keySet().stream().map(Pattern.class::cast).toList();
  }
}
