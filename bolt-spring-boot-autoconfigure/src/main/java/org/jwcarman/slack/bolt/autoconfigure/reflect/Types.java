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

import java.lang.reflect.RecordComponent;
import java.util.Map;

import org.springframework.util.ReflectionUtils;

/** Utility methods for reflective type operations. */
public class Types {

  /**
   * Creates a new instance of the given record type using its canonical constructor.
   *
   * @param recordType the record class to instantiate
   * @param args the constructor arguments, matching the record components in order
   * @return the new record instance
   * @throws IllegalArgumentException if the type is not a record or cannot be constructed
   */
  public static Object newRecord(Class<?> recordType, Object[] args) {
    try {
      RecordComponent[] components = recordType.getRecordComponents();
      Class<?>[] paramTypes = new Class<?>[components.length];
      for (int i = 0; i < components.length; i++) {
        paramTypes[i] = components[i].getType();
      }
      var constructor = recordType.getDeclaredConstructor(paramTypes);
      ReflectionUtils.makeAccessible(constructor);
      return constructor.newInstance(args);
    } catch (ReflectiveOperationException e) {
      throw new IllegalArgumentException("Failed to construct " + recordType.getSimpleName(), e);
    }
  }

  // ------------------------------ FIELDS ------------------------------

  private static final Map<Class<?>, Object> NULL_VALUES =
      Map.of(
          Integer.TYPE,
          0,
          Long.TYPE,
          0L,
          Short.TYPE,
          (short) 0,
          Byte.TYPE,
          (byte) 0,
          Double.TYPE,
          0.0,
          Float.TYPE,
          0.0f,
          Character.TYPE,
          '\0',
          Boolean.TYPE,
          false);

  // -------------------------- STATIC METHODS --------------------------

  /**
   * Returns the default null/zero value for the given type, or {@code null} for reference types.
   *
   * @param type the class to get the null value for
   * @return the default value for primitives, or {@code null} for reference types
   */
  public static Object nullValue(Class<?> type) {
    return NULL_VALUES.getOrDefault(type, null);
  }

  // --------------------------- CONSTRUCTORS ---------------------------

  private Types() {
    // Utility class
  }
}
