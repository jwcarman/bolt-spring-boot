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

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import org.springframework.test.context.TestContext;
import org.springframework.test.context.TestContextAnnotationUtils;
import org.springframework.test.context.TestExecutionListener;

/**
 * Resets the {@link MockSlack} before each test, since tests share the application. After the test,
 * checks that the manifest has the scopes for the calls it got.
 */
class MockSlackListener implements TestExecutionListener {

  @Override
  public void beforeTestMethod(TestContext testContext) {
    mockSlack(testContext).ifPresent(MockSlack::reset);
  }

  @Override
  public void afterTestMethod(TestContext testContext) {
    var annotation =
        TestContextAnnotationUtils.findMergedAnnotation(
            testContext.getTestClass(), AutoConfigureMockSlack.class);
    if (annotation != null && !annotation.manifest().isEmpty()) {
      mockSlack(testContext).ifPresent(slack -> checkScopes(Path.of(annotation.manifest()), slack));
    }
  }

  private static void checkScopes(Path manifest, MockSlack slack) {
    if (Files.notExists(manifest)) {
      throw new AssertionError(
          manifest.toAbsolutePath()
              + " does not exist. A test with SlackManifest.read(...).problems(context) writes it.");
    }
    var problems = SlackManifest.read(manifest).missingScopes(slack.calls());
    if (!problems.isEmpty()) {
      throw new AssertionError(String.join("\n", problems));
    }
  }

  private static Optional<MockSlack> mockSlack(TestContext testContext) {
    return testContext.hasApplicationContext()
        ? Optional.ofNullable(
            testContext.getApplicationContext().getBeanProvider(MockSlack.class).getIfAvailable())
        : Optional.empty();
  }
}
