package com.leads.platform.opportunity.infrastructure;

import com.leads.platform.common.JsonHelper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;

@Component
public class DiscussionWebSocketHandler extends TextWebSocketHandler {
    private static final Logger log = LoggerFactory.getLogger(DiscussionWebSocketHandler.class);

    private final Set<WebSocketSession> sessions = new CopyOnWriteArraySet<>();
    private final JsonHelper json;

    public DiscussionWebSocketHandler(JsonHelper json) {
        this.json = json;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        sessions.add(session);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        sessions.remove(session);
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        sessions.remove(session);
    }

    public void broadcast(Map<String, Object> payload) {
        TextMessage text = new TextMessage(json.toJson(payload));
        for (WebSocketSession session : sessions) {
            sendSafe(session, text, null);
        }
    }

    public void sendToUser(String username, Map<String, Object> payload) {
        if (username == null || username.isBlank()) return;
        TextMessage text = new TextMessage(json.toJson(payload));
        for (WebSocketSession session : sessions) {
            sendSafe(session, text, username);
        }
    }

    private void sendSafe(WebSocketSession session, TextMessage message, String targetUsername) {
        if (!session.isOpen()) {
            sessions.remove(session);
            return;
        }
        if (targetUsername != null) {
            Object sessionUser = session.getAttributes().get("username");
            if (!targetUsername.equals(sessionUser)) {
                return;
            }
        }
        synchronized (session) {
            try {
                session.sendMessage(message);
            } catch (IOException e) {
                log.debug("Failed to push WebSocket message: {}", e.getMessage());
                sessions.remove(session);
            }
        }
    }
}
