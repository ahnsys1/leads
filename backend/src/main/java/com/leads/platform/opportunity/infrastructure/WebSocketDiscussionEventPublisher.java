package com.leads.platform.opportunity.infrastructure;

import com.leads.platform.opportunity.domain.DiscussionEvent;
import com.leads.platform.opportunity.domain.DiscussionEventPublisher;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class WebSocketDiscussionEventPublisher implements DiscussionEventPublisher {
    private final DiscussionWebSocketHandler handler;

    public WebSocketDiscussionEventPublisher(DiscussionWebSocketHandler handler) {
        this.handler = handler;
    }

    @Override
    public void publishToUsers(List<String> usernames, DiscussionEvent event) {
        Map<String, Object> payload = toPayload(event);
        for (String username : usernames) {
            handler.sendToUser(username, payload);
        }
    }

    @Override
    public void publishToUser(String username, DiscussionEvent event) {
        handler.sendToUser(username, toPayload(event));
    }

    private static Map<String, Object> toPayload(DiscussionEvent event) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", event.type());
        payload.put("discussionId", event.discussionId() != null ? event.discussionId().toString() : null);
        payload.put("leadId", event.leadId() != null ? event.leadId().toString() : null);
        payload.put("opportunityId", event.opportunityId() != null ? event.opportunityId().toString() : null);
        payload.put("authorUsername", event.authorUsername());
        return payload;
    }
}
