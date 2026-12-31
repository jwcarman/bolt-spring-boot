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
package org.jwcarman.slack.example.agent;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Stands in for a language model: it only counts the words, and takes its time over each. */
@Component
public class Assistant {

  private final Duration timePerWord;

  public Assistant(@Value("${agent.time-per-word:1s}") Duration timePerWord) {
    this.timePerWord = timePerWord;
  }

  public String answer(String question) throws InterruptedException {
    if (question.isBlank()) {
      throw new IllegalArgumentException("There is no question");
    }
    var words = question.strip().split("\\s+").length;
    Thread.sleep(timePerWord.multipliedBy(words));
    return "That was %d words.".formatted(words);
  }
}
