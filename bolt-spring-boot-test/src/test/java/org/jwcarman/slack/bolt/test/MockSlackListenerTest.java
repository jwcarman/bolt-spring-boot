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

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.context.TestContextManager;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class MockSlackListenerTest {

  static class TestWithoutAContext {}

  @Test
  void does_not_start_an_application_that_a_test_has_not_started() {
    var testContext = new TestContextManager(TestWithoutAContext.class).getTestContext();

    new MockSlackListener().beforeTestMethod(testContext);

    assertThat(testContext.hasApplicationContext()).isFalse();
  }

  @AutoConfigureMockSlack(manifest = "manifest.json")
  static class TestThatNeverStarted {}

  @ParameterizedTest
  @ValueSource(classes = {TestWithoutAContext.class, TestThatNeverStarted.class})
  void checks_nothing_without_an_application(Class<?> testClass) {
    var testContext = new TestContextManager(testClass).getTestContext();

    assertThatCode(() -> new MockSlackListener().afterTestMethod(testContext))
        .doesNotThrowAnyException();
  }
}
