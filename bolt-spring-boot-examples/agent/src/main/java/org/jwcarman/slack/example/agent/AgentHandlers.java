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

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.jwcarman.slack.bolt.annotation.Event;
import org.jwcarman.slack.bolt.annotation.SlackController;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.slack.api.bolt.context.builtin.EventContext;
import com.slack.api.methods.MethodsClient;
import com.slack.api.methods.SlackApiException;
import com.slack.api.model.AppContext;
import com.slack.api.model.event.AgentSessionStoppedEvent;
import com.slack.api.model.event.AppContextChangedEvent;
import com.slack.api.model.event.MessageChangedEvent;
import com.slack.api.model.event.MessageEvent;

/** Each thread in the Messages tab is a session with the agent. */
@SlackController
public class AgentHandlers {

  private static final Logger log = LoggerFactory.getLogger(AgentHandlers.class);

  /** A conversation, and the client to continue it with. */
  private record Session(MethodsClient client, String channel, String thread) {

    void say(String text) throws IOException, SlackApiException {
      client.chatPostMessage(message -> message.channel(channel).threadTs(thread).text(text));
    }

    void working() throws IOException, SlackApiException {
      status("processing");
    }

    /** Slack shows that the agent is working until it hears this. */
    void done() throws IOException, SlackApiException {
      status("active");
    }

    private void status(String status) throws IOException, SlackApiException {
      client.agentsSessionsSetStatus(
          session -> session.channelId(channel).threadTs(thread).status(status));
    }
  }

  private final Assistant assistant;
  private final Map<String, Thread> working = new ConcurrentHashMap<>();

  public AgentHandlers(Assistant assistant) {
    this.assistant = assistant;
  }

  /** Slack wants an acknowledgement within three seconds, so the answer comes from a thread. */
  @Event(MessageEvent.class)
  public void question(MessageEvent message, EventContext context)
      throws IOException, SlackApiException {
    var thread = message.getThreadTs() == null ? message.getTs() : message.getThreadTs();
    var session = new Session(context.client(), message.getChannel(), thread);
    session.working();

    var worker = Thread.ofVirtual().unstarted(() -> answer(message, session));
    working.put(thread, worker);
    worker.start();
  }

  /** The user clicked the stop button, which Slack only shows to apps that get this event. */
  @Event(AgentSessionStoppedEvent.class)
  public void stop(AgentSessionStoppedEvent stopped, EventContext context)
      throws IOException, SlackApiException {
    var worker = working.remove(stopped.getThreadTs());
    if (worker != null) {
      worker.interrupt();
    }
    var session = new Session(context.client(), stopped.getChannel(), stopped.getThreadTs());
    session.say("Stopped.");
    session.done();
  }

  /** Slack only says what the user is looking at, in every message too, to apps that get this. */
  @Event(AppContextChangedEvent.class)
  public void contextChanged(AppContextChangedEvent changed) {
    log.debug("{} is looking at {}", changed.getUser(), changed.getContext());
  }

  /** Slack reports each new status of the agent as a change of the message it answers. */
  @Event(MessageChangedEvent.class)
  public void messageChanged(MessageChangedEvent changed) {
    log.debug("Message {} changed", changed.getMessage().getTs());
  }

  private void answer(MessageEvent message, Session session) {
    try {
      session.say(assistant.answer(message.getText()) + lookingAt(message.getAppContext()));
      session.done();
    } catch (InterruptedException _) {
      // the stop button's handler does the rest
      Thread.currentThread().interrupt();
    } catch (IOException | SlackApiException | RuntimeException e) {
      log.error("No answer", e);
      giveUp(session);
    } finally {
      working.remove(session.thread(), Thread.currentThread());
    }
  }

  private static void giveUp(Session session) {
    try {
      session.say("Sorry, something went wrong.");
      session.done();
    } catch (IOException | SlackApiException e) {
      log.error("Slack did not get the bad news", e);
    }
  }

  private static String lookingAt(AppContext context) {
    if (context == null || context.getEntities() == null) {
      return "";
    }
    return context.getEntities().stream()
        .filter(entity -> AppContext.Entity.TYPE_CHANNEL_ID.equals(entity.getType()))
        .findFirst()
        .map(entity -> " You are looking at <#%s>.".formatted(entity.getValue().getStringValue()))
        .orElse("");
  }
}
