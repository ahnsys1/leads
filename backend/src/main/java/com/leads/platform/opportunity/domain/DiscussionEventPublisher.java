package com.leads.platform.opportunity.domain;

import java.util.List;

public interface DiscussionEventPublisher {
    void publishToUsers(List<String> usernames, DiscussionEvent event);
    void publishToUser(String username, DiscussionEvent event);
}
