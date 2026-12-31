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
package org.jwcarman.slack.bolt.autoconfigure.reflect;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Method;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;
import org.jwcarman.slack.bolt.autoconfigure.SlackHandlerInvocationException;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class MethodsTest {

  // --- Public static test bean so reflection can access it ---

  public static class TestBean {

    public String hello() {
      return "world";
    }

    public String throwsException() throws Exception {
      throw new Exception("boom");
    }
  }

  private final TestBean bean = new TestBean();

  @Test
  void invokes_public_method() throws Exception {
    Method method = TestBean.class.getDeclaredMethod("hello");
    String result = Methods.invoke(String.class, bean, method, new Object[0]);
    assertThat(result).isEqualTo("world");
  }

  @Test
  void throws_slack_handler_invocation_exception_on_error() throws Exception {
    Method method = TestBean.class.getDeclaredMethod("throwsException");
    assertThatThrownBy(() -> Methods.invoke(String.class, bean, method, new Object[0]))
        .isInstanceOf(SlackHandlerInvocationException.class)
        .hasRootCauseMessage("boom");
  }

  @Test
  void names_the_method_that_cannot_be_called() throws Exception {
    // Protected, so only java.lang and subclasses may call it
    Method method = Object.class.getDeclaredMethod("clone");
    assertThatThrownBy(() -> Methods.invoke(String.class, bean, method, new Object[0]))
        .isInstanceOf(SlackHandlerInvocationException.class)
        .hasMessageContaining("clone")
        .hasCauseInstanceOf(IllegalAccessException.class);
  }
}
