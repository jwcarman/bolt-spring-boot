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
package org.jwcarman.slack.bolt.core.parameter;

import java.util.Map;
import java.util.Optional;

import com.slack.api.bolt.request.builtin.ViewSubmissionRequest;
import com.slack.api.model.view.ViewState;

/** Reads the inputs of a submitted modal. */
final class SubmittedInputs {

  private SubmittedInputs() {}

  /** The inputs by block ID, and in each block by action ID. */
  static Map<String, Map<String, ViewState.Value>> of(String annotation, Object request) {
    if (!(request instanceof ViewSubmissionRequest submission)) {
      throw new IllegalArgumentException(
          "@" + annotation + " not supported for " + request.getClass().getSimpleName());
    }
    return Optional.ofNullable(submission.getPayload().getView().getState())
        .map(ViewState::getValues)
        .orElseGet(Map::of);
  }

  /** The inputs of the block with this name, by action ID. */
  static Map<String, ViewState.Value> ofBlock(String blockName, Object request) {
    var blocks = of("Block", request);
    return InputField.resolveName(blockName, blocks.keySet())
        .map(blocks::get)
        .orElseThrow(
            () ->
                new IllegalArgumentException("Block '" + blockName + "' not found in view state"));
  }
}
