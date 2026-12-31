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
package org.jwcarman.slack.bolt.autoconfigure.method;

import java.io.IOException;

import com.slack.api.bolt.context.Context;
import com.slack.api.bolt.response.Response;
import com.slack.api.methods.SlackApiException;

/**
 * Invokes a handler method with resolved parameters and converts the return value to a Response.
 *
 * @param <R> the request type
 * @param <C> the context type
 */
public interface MethodBinding<R, C extends Context> {

  /**
   * Invokes the bound handler method.
   *
   * @param request the Slack request
   * @param ctx the Bolt context
   * @return the handler response
   * @throws IOException if the handler method throws it
   * @throws SlackApiException if the handler method throws it
   */
  Response invoke(R request, C ctx) throws IOException, SlackApiException;
}
