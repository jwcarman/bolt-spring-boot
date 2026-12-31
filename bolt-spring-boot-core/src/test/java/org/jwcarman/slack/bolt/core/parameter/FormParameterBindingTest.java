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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Set;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.jwcarman.slack.bolt.annotation.bind.ActionId;
import org.jwcarman.slack.bolt.annotation.bind.Block;
import org.jwcarman.slack.bolt.core.TestRequests;
import org.springframework.core.convert.support.DefaultConversionService;

/** Which input of a modal goes to which component of a {@code @Form} record. */
@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class FormParameterBindingTest {

  record Ticket(String title, Integer priority) {}

  /** The inputs of a modal as Slack sent them. Slack made up the IDs such as {@code n4gLT}. */
  private static final String SENT_BY_SLACK =
      """
      {
        "hours": {
          "from": {
            "type": "timepicker",
            "selected_time": "05:00"
          },
          "to": {
            "type": "timepicker",
            "selected_time": "08:00"
          }
        },
        "title": {
          "n4gLT": {
            "type": "plain_text_input",
            "value": "Test Title"
          }
        },
        "priority-block": {
          "hU+XQ": {
            "type": "static_select",
            "selected_option": {
              "text": {
                "type": "plain_text",
                "text": "High",
                "emoji": true
              },
              "value": "HIGH"
            }
          }
        },
        "due-date": {
          "ol+T3": {
            "type": "datepicker",
            "selected_date": "2027-01-08"
          }
        },
        "c5KHF": {
          "how-many": {
            "type": "number_input",
            "value": "6"
          }
        },
        "topics": {
          "jYWnH": {
            "type": "checkboxes",
            "selected_options": [
              {
                "text": {
                  "type": "plain_text",
                  "text": "Hardware",
                  "emoji": true
                },
                "value": "HARDWARE"
              },
              {
                "text": {
                  "type": "plain_text",
                  "text": "Software",
                  "emoji": true
                },
                "value": "SOFTWARE"
              }
            ]
          }
        },
        "comments": {
          "SUDcW": {
            "type": "plain_text_input",
            "value": "This is a comment!"
          }
        }
      }""";

  /** The same modal, with only its title and priority filled in. */
  private static final String SENT_BY_SLACK_WITHOUT_OPTIONAL_INPUTS =
      """
      {
        "hours": {
          "from": {
            "type": "timepicker"
          },
          "to": {
            "type": "timepicker"
          }
        },
        "title": {
          "n4gLT": {
            "type": "plain_text_input",
            "value": "My Title"
          }
        },
        "priority-block": {
          "hU+XQ": {
            "type": "static_select",
            "selected_option": {
              "text": {
                "type": "plain_text",
                "text": "Low",
                "emoji": true
              },
              "value": "LOW"
            }
          }
        },
        "due-date": {
          "ol+T3": {
            "type": "datepicker"
          }
        },
        "c5KHF": {
          "how-many": {
            "type": "number_input"
          }
        },
        "topics": {
          "jYWnH": {
            "type": "checkboxes",
            "selected_options": []
          }
        },
        "comments": {
          "SUDcW": {
            "type": "plain_text_input"
          }
        }
      }""";

  enum Priority {
    LOW,
    HIGH
  }

  enum Topic {
    HARDWARE,
    SOFTWARE
  }

  record SentTicket(
      String title,
      @Block("priority-block") Priority priority,
      LocalDate dueDate,
      @ActionId("how-many") Integer count,
      Set<Topic> topics,
      String comments,
      LocalTime from,
      LocalTime to) {}

  record Name(String firstName) {}

  record NamedAction(@ActionId("the-title") String title) {}

  record NamedBlock(@Block("b2") String title) {}

  record KebabBlock(@Block("ticketTitle") String text) {}

  record OwnName(@Block String title) {}

  record NamedBoth(@Block("b2") @ActionId("the-title") String title) {}

  static class NotARecord {}

  @Test
  void a_modal_as_Slack_sent_it_becomes_a_record() {
    assertThat(bind(SentTicket.class, SENT_BY_SLACK))
        .isEqualTo(
            new SentTicket(
                "Test Title",
                Priority.HIGH,
                LocalDate.of(2027, 1, 8),
                6,
                Set.of(Topic.HARDWARE, Topic.SOFTWARE),
                "This is a comment!",
                LocalTime.of(5, 0),
                LocalTime.of(8, 0)));
  }

  @Test
  void inputs_that_nobody_touched_are_null_or_empty() {
    assertThat(bind(SentTicket.class, SENT_BY_SLACK_WITHOUT_OPTIONAL_INPUTS))
        .isEqualTo(
            new SentTicket("My Title", Priority.LOW, null, null, Set.of(), null, null, null));
  }

  @Nested
  class A_component_gets {

    @Test
    void the_only_input_of_the_block_with_its_name() {
      assertThat(
              bind(
                  Ticket.class,
                  """
                  {"title": {"x1": {"type": "plain_text_input", "value": "Printer"}},
                   "priority": {"x2": {"type": "static_select", "selected_option": {"value": "2"}}}}"""))
          .isEqualTo(new Ticket("Printer", 2));
    }

    @Test
    void the_input_with_its_name_in_any_block() {
      assertThat(
              bind(
                  Ticket.class,
                  """
                  {"b1": {"title": {"type": "plain_text_input", "value": "Printer"}},
                   "b2": {"priority": {"type": "number_input", "value": "2"}}}"""))
          .isEqualTo(new Ticket("Printer", 2));
    }

    @Test
    void the_input_with_its_name_from_a_block_with_its_name_and_several_inputs() {
      assertThat(
              bind(
                  Name.class,
                  """
                  {"first_name": {"other": {"type": "users_select", "selected_user": "U1"},
                                  "first-name": {"type": "users_select", "selected_user": "U2"}}}"""))
          .isEqualTo(new Name("U2"));
    }

    @Test
    void the_block_with_its_name_before_an_input_with_its_name() {
      assertThat(
              bind(
                  Name.class,
                  "{\"b\": {\"firstName\": %s}, \"first-name\": {\"x\": %s}}"
                      .formatted(text("action"), text("block"))))
          .isEqualTo(new Name("block"));
    }

    @Test
    void the_input_that_its_ActionId_names() {
      assertThat(
              bind(
                  NamedAction.class,
                  "{\"title\": {\"x\": %s}, \"b\": {\"the-title\": %s}}"
                      .formatted(text("no"), text("yes"))))
          .isEqualTo(new NamedAction("yes"));
    }

    @Test
    void the_only_input_of_the_block_that_its_Block_annotation_names() {
      assertThat(
              bind(
                  NamedBlock.class,
                  "{\"b1\": {\"title\": %s}, \"b2\": {\"x\": %s}}"
                      .formatted(text("no"), text("yes"))))
          .isEqualTo(new NamedBlock("yes"));
    }

    @Test
    void the_input_with_its_name_in_the_block_that_its_Block_annotation_names() {
      assertThat(
              bind(
                  NamedBlock.class,
                  "{\"b1\": {\"title\": %s}, \"b2\": {\"x\": %s, \"title\": %s}}"
                      .formatted(text("no"), text("neither"), text("yes"))))
          .isEqualTo(new NamedBlock("yes"));
    }

    @Test
    void the_block_that_its_Block_annotation_names_in_kebab_case() {
      assertThat(bind(KebabBlock.class, "{\"ticket-title\": {\"x\": %s}}".formatted(text("yes"))))
          .isEqualTo(new KebabBlock("yes"));
    }

    @Test
    void the_block_with_its_own_name_when_its_Block_annotation_has_none() {
      assertThat(
              bind(
                  OwnName.class,
                  "{\"b1\": {\"title\": %s}, \"title\": {\"x\": %s, \"title\": %s}}"
                      .formatted(text("no"), text("neither"), text("yes"))))
          .isEqualTo(new OwnName("yes"));
    }

    @Test
    void the_input_that_both_annotations_name() {
      assertThat(
              bind(
                  NamedBoth.class,
                  "{\"b1\": {\"the-title\": %s}, \"b2\": {\"the-title\": %s}}"
                      .formatted(text("no"), text("yes"))))
          .isEqualTo(new NamedBoth("yes"));
    }

    @Test
    void nothing_when_the_user_left_the_input_empty() {
      assertThat(
              bind(
                  Ticket.class,
                  """
                  {"title": {"x1": {"type": "plain_text_input", "value": null}},
                   "priority": {"x2": {"type": "static_select", "selected_option": null}}}"""))
          .isEqualTo(new Ticket(null, null));
    }
  }

  @Nested
  class Fails_with_a_hint {

    @Test
    void when_no_input_has_the_name() {
      var values = "{\"b1\": {\"title\": %s}}".formatted(text("x"));

      assertThatThrownBy(() -> bind(Name.class, values))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessage("No input for 'firstName'. The modal has these, by block ID: {b1=[title]}");
    }

    @Test
    void when_the_named_block_is_missing() {
      var values = "{\"b1\": {\"title\": %s}}".formatted(text("x"));

      assertThatThrownBy(() -> bind(NamedBlock.class, values))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("No input for 'title'");
    }

    @Test
    void when_the_named_block_lacks_the_named_action() {
      var values = "{\"b2\": {\"title\": %s}}".formatted(text("x"));

      assertThatThrownBy(() -> bind(NamedBoth.class, values))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("No input for 'title'");
    }

    @Test
    void when_several_blocks_have_the_input() {
      var values =
          "{\"b1\": {\"the-title\": %s}, \"b2\": {\"the-title\": %s}}"
              .formatted(text("x"), text("y"));

      assertThatThrownBy(() -> bind(NamedAction.class, values))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("Name the block with @Block");
    }

    @Test
    void when_the_request_is_no_submission() {
      var binding = new FormParameterBinding(Name.class, new DefaultConversionService());
      var command = TestRequests.slashCommand("text=hello");

      assertThatThrownBy(() -> binding.resolve(command, null))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("@Form not supported");
    }

    @Test
    void when_the_type_is_no_record() {
      var conversions = new DefaultConversionService();

      assertThatThrownBy(() -> new FormParameterBinding(NotARecord.class, conversions))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("A @Form parameter must be a record");
    }
  }

  private static String text(String value) {
    return "{\"type\": \"plain_text_input\", \"value\": \"%s\"}".formatted(value);
  }

  private static Object bind(Class<?> recordType, String values) {
    return new FormParameterBinding(recordType, new DefaultConversionService())
        .resolve(
            TestRequests.viewSubmission(
                "{\"user\": {\"id\": \"U1\"}, \"view\": {\"state\": {\"values\": %s}}}"
                    .formatted(values)),
            null);
  }
}
