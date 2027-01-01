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
package org.jwcarman.slack.example.tickets;

/** A ticket. Nobody has claimed it while {@code claimedBy} is null. */
public record Ticket(
    String id, String title, Priority priority, String openedBy, String claimedBy) {
  public enum Priority {
    LOW,
    NORMAL,
    URGENT
  }

  Ticket claimedBy(String userId) {
    return new Ticket(id, title, priority, openedBy, userId);
  }
}
