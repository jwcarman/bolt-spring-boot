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
package org.jwcarman.slack.bolt.core.reflect;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayNameGeneration;
import org.junit.jupiter.api.DisplayNameGenerator;
import org.junit.jupiter.api.Test;

@DisplayNameGeneration(DisplayNameGenerator.ReplaceUnderscores.class)
class TypesTest {

  public record ValidRecord(String name, int age) {}

  @Test
  void new_record_constructs_successfully() {
    var result = Types.recordFactory(ValidRecord.class).apply(new Object[] {"Alice", 30});
    assertThat(result).isInstanceOf(ValidRecord.class);
    var validRecord = (ValidRecord) result;
    assertThat(validRecord.name()).isEqualTo("Alice");
    assertThat(validRecord.age()).isEqualTo(30);
  }

  public record ThrowingRecord(String value) {
    public ThrowingRecord {
      throw new RuntimeException("constructor failed");
    }
  }

  @Test
  void new_record_throws_when_constructor_fails() {
    var factory = Types.recordFactory(ThrowingRecord.class);
    var arguments = new Object[] {"test"};
    assertThatThrownBy(() -> factory.apply(arguments))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("ThrowingRecord");
  }

  @Test
  void returns_zero_for_int() {
    assertThat(Types.nullValue(int.class)).isEqualTo(0);
  }

  @Test
  void returns_zero_for_long() {
    assertThat(Types.nullValue(long.class)).isEqualTo(0L);
  }

  @Test
  void returns_zero_for_short() {
    assertThat(Types.nullValue(short.class)).isEqualTo((short) 0);
  }

  @Test
  void returns_zero_for_byte() {
    assertThat(Types.nullValue(byte.class)).isEqualTo((byte) 0);
  }

  @Test
  void returns_zero_for_double() {
    assertThat(Types.nullValue(double.class)).isEqualTo(0.0);
  }

  @Test
  void returns_zero_for_float() {
    assertThat(Types.nullValue(float.class)).isEqualTo(0.0f);
  }

  @Test
  void returns_null_char_for_char() {
    assertThat(Types.nullValue(char.class)).isEqualTo('\0');
  }

  @Test
  void returns_false_for_boolean() {
    assertThat(Types.nullValue(boolean.class)).isEqualTo(false);
  }

  @Test
  void returns_null_for_reference_type() {
    assertThat(Types.nullValue(String.class)).isNull();
  }
}
