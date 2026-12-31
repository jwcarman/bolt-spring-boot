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
package org.jwcarman.slack.bolt.core.aot;

import java.util.List;

import org.springframework.aot.hint.MemberCategory;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.RuntimeHintsRegistrar;
import org.springframework.aot.hint.TypeReference;
import org.springframework.beans.factory.annotation.AnnotatedBeanDefinition;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.io.DefaultResourceLoader;

/**
 * Lets Bolt read and write JSON in a native image. Bolt does so with Gson, by reflection, and ships
 * no reachability metadata. Its types are found by scanning, so a new version needs no list here
 * kept in step.
 */
final class BoltRuntimeHints implements RuntimeHintsRegistrar {

  /** The packages, with those below them, whose classes Bolt turns into JSON or creates from it. */
  private static final List<String> JSON_PACKAGES =
      List.of(
          "com.slack.api.model",
          "com.slack.api.methods.response",
          "com.slack.api.app_backend",
          "com.slack.api.bolt.model",
          // has a private class for the envelope of an event
          "com.slack.api.bolt.util",
          // has the envelope of a request in Socket Mode
          "com.slack.api.bolt.jakarta_socket_mode.request",
          "com.slack.api.webhook",
          "com.slack.api.audit.response",
          "com.slack.api.scim.model",
          "com.slack.api.scim.response",
          "com.slack.api.scim2.model",
          "com.slack.api.scim2.response",
          "com.slack.api.status",
          "com.slack.api.socket_mode.request",
          "com.slack.api.socket_mode.response");

  @Override
  public void registerHints(RuntimeHints hints, ClassLoader classLoader) {
    var scanner = new JsonTypeScanner(classLoader);
    JSON_PACKAGES.stream()
        .flatMap(name -> scanner.findCandidateComponents(name).stream())
        .map(BeanDefinition::getBeanClassName)
        .forEach(name -> registerJsonType(hints, TypeReference.of(name)));
  }

  /**
   * Gson needs the fields, and creates an object without a constructor if it finds no usable one.
   */
  static void registerJsonType(RuntimeHints hints, TypeReference type) {
    hints
        .reflection()
        .registerType(
            type,
            MemberCategory.ACCESS_DECLARED_FIELDS,
            MemberCategory.INVOKE_DECLARED_CONSTRUCTORS,
            MemberCategory.UNSAFE_ALLOCATED);
  }

  /** Finds classes without loading them, because some need libraries that may be absent. */
  private static final class JsonTypeScanner extends ClassPathScanningCandidateComponentProvider {

    private JsonTypeScanner(ClassLoader classLoader) {
      super(false);
      setResourceLoader(new DefaultResourceLoader(classLoader));
      addIncludeFilter(
          (reader, factory) -> !reader.getClassMetadata().getClassName().endsWith("Builder"));
    }

    @Override
    protected boolean isCandidateComponent(AnnotatedBeanDefinition definition) {
      return !definition.getMetadata().isInterface();
    }
  }
}
