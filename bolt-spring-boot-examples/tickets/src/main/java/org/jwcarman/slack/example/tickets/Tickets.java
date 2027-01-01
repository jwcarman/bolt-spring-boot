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

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;

/** Keeps the tickets in memory, so they are gone after a restart. */
@Service
public class Tickets {

  private final Map<String, Ticket> tickets = new LinkedHashMap<>();

  /** Opens a ticket, unless an unclaimed one has the same title. */
  public synchronized Optional<Ticket> open(String title, Ticket.Priority priority, String userId) {
    if (tickets.values().stream()
        .anyMatch(t -> t.claimedBy() == null && t.title().equalsIgnoreCase(title))) {
      return Optional.empty();
    }
    var ticket = new Ticket(UUID.randomUUID().toString(), title, priority, userId, null);
    tickets.put(ticket.id(), ticket);
    return Optional.of(ticket);
  }

  /** The ticket with whoever claimed it first, or empty if there is no such ticket. */
  public synchronized Optional<Ticket> claim(String id, String userId) {
    return Optional.ofNullable(
        tickets.computeIfPresent(
            id, (key, ticket) -> ticket.claimedBy() == null ? ticket.claimedBy(userId) : ticket));
  }

  /** Forgets a ticket, so that one with its title can be opened again. */
  public synchronized void discard(Ticket ticket) {
    tickets.remove(ticket.id());
  }
}
