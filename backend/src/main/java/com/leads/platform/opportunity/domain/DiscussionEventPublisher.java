package com.leads.platform.opportunity.domain;

public interface DiscussionEventPublisher {
    void publishToAll(DiscussionEvent event);
    void publishToUser(String username, DiscussionEvent event);
}
