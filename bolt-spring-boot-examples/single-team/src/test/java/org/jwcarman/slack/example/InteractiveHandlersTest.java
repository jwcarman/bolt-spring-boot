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
package org.jwcarman.slack.example;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.jwcarman.slack.example.InteractiveHandlers.FeedbackForm;
import org.jwcarman.slack.example.InteractiveHandlers.StatusResponse;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/**
 * Demonstrates unit testing interactive handlers. The @Form record binding means your handler
 * receives a simple record — no Slack API objects needed in tests.
 */
@ExtendWith(OutputCaptureExtension.class)
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class InteractiveHandlersTest {

  private final InteractiveHandlers handlers = new InteractiveHandlers();

  @Test
  void on_feedback_rating_logs_the_rating(CapturedOutput output) {
    // void handler with @UserId and @ActionValue — just call with values
    handlers.onFeedbackRating("U123", "5");
    assertThat(output).contains("User U123 rated: 5");
  }

  @Test
  void on_feedback_submit_logs_the_feedback(CapturedOutput output) {
    // @Form record binding — test with a plain record, no view state needed
    var feedback = new FeedbackForm(3, "Great framework!");
    handlers.onFeedbackSubmit("U456", feedback);
    assertThat(output).contains("Feedback from U456: 3 (Great framework!)");
  }

  @Test
  void get_status_returns_response() {
    // JSON return type — returns a record
    StatusResponse response = handlers.getStatus("U789");
    assertThat(response.status()).isEqualTo("ok");
    assertThat(response.userId()).isEqualTo("U789");
  }
}
