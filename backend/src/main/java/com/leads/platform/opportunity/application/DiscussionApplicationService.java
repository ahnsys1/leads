package com.leads.platform.opportunity.application;

import com.leads.platform.auth.application.PermissionService;
import com.leads.platform.auth.domain.UserAccount;
import com.leads.platform.auth.domain.UserRepository;
import com.leads.platform.common.ApiException;
import com.leads.platform.common.AuditLogService;
import com.leads.platform.opportunity.domain.DiscussionEntityStatus;
import com.leads.platform.opportunity.domain.DiscussionEntityType;
import com.leads.platform.opportunity.domain.DiscussionEvent;
import com.leads.platform.opportunity.domain.DiscussionEventPublisher;
import com.leads.platform.opportunity.domain.DiscussionMessage;
import com.leads.platform.opportunity.domain.DiscussionRefs;
import com.leads.platform.opportunity.domain.DiscussionRepository;
import com.leads.platform.opportunity.domain.DiscussionSummary;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class DiscussionApplicationService {
    private final DiscussionRepository discussions;
    private final UserRepository users;
    private final PermissionService perms;
    private final AuditLogService audit;
    private final DiscussionEventPublisher eventPublisher;

    public DiscussionApplicationService(DiscussionRepository discussions,
                                        UserRepository users,
                                        PermissionService perms,
                                        AuditLogService audit,
                                        DiscussionEventPublisher eventPublisher) {
        this.discussions = discussions;
        this.users = users;
        this.perms = perms;
        this.audit = audit;
        this.eventPublisher = eventPublisher;
    }

    public Map<String, DiscussionEntityStatus> getStatus(String entityType, List<String> entityIds) {
        DiscussionEntityType type = DiscussionEntityType.parse(entityType);
        requireEntityRead(type);

        Map<String, DiscussionEntityStatus> result = new LinkedHashMap<>();
        if (entityIds == null || entityIds.isEmpty()) {
            return result;
        }

        String username = AuditLogService.currentUsername();
        List<UUID> parsedIds = entityIds.stream()
                .filter(s -> s != null && !s.isBlank())
                .map(s -> parseUuid(s.trim(), "entityId"))
                .distinct()
                .toList();

        for (UUID id : parsedIds) {
            if (!canAccessEntityDiscussion(type, id)) {
                result.put(id.toString(), new DiscussionEntityStatus(
                        id.toString(), 0, 0, 0, false, null
                ));
                continue;
            }
            List<DiscussionSummary> threads = discussions.findDiscussionsForEntity(type, id, username);
            long msgCount = 0;
            long unreadCount = 0;
            Instant lastAt = null;
            for (DiscussionSummary t : threads) {
                msgCount += t.messageCount();
                unreadCount += t.unreadCount();
                Instant tAt = t.lastMessageAt();
                if (tAt != null && (lastAt == null || tAt.isAfter(lastAt))) {
                    lastAt = tAt;
                }
            }
            result.put(id.toString(), new DiscussionEntityStatus(
                    id.toString(), threads.size(), msgCount, unreadCount, unreadCount > 0, lastAt
            ));
        }
        return result;
    }

    public List<DiscussionSummary> listDiscussions(String entityType, String entityId) {
        DiscussionEntityType type = DiscussionEntityType.parse(entityType);
        requireEntityRead(type);
        UUID id = parseUuid(entityId, "entityId");
        requireEntityExists(type, id);
        requireEntityDiscussionAccess(type, id);
        return discussions.findDiscussionsForEntity(type, id, AuditLogService.currentUsername());
    }

    @Transactional
    public DiscussionSummary createDiscussion(String entityType,
                                              String entityId,
                                              String rawTitle,
                                              String rawInitialMessage) {
        DiscussionEntityType type = DiscussionEntityType.parse(entityType);
        requireEntityRead(type);
        UUID id = parseUuid(entityId, "entityId");
        requireEntityExists(type, id);
        requireEntityDiscussionAccess(type, id);

        String title = rawTitle == null ? "" : rawTitle.trim();
        if (title.isEmpty()) {
            throw ApiException.badRequest("Zadejte nadpis diskuze.");
        }
        if (title.length() > 200) {
            throw ApiException.badRequest("Nadpis diskuze může mít maximálně 200 znaků.");
        }

        UUID leadId;
        UUID opportunityId;
        if (type == DiscussionEntityType.OPPORTUNITY) {
            opportunityId = id;
            leadId = discussions.findSourceLeadId(id).orElse(null);
        } else {
            leadId = id;
            opportunityId = discussions.findFirstOpportunityIdByLead(id).orElse(null);
        }

        String username = AuditLogService.currentUsername();
        UUID discussionId = discussions.insertDiscussion(title, leadId, opportunityId, username);

        String initialMessage = rawInitialMessage == null ? "" : rawInitialMessage.trim();
        if (!initialMessage.isEmpty()) {
            insertMessage(discussionId, username, initialMessage);
        }
        markReadInternal(discussionId, username);

        audit.log("CREATE_DISCUSSION", "discussions", String.valueOf(discussionId),
                Map.of("entityType", type.code(), "entityId", entityId, "title", title));

        DiscussionEvent event = new DiscussionEvent(
                "DISCUSSION_CREATED", discussionId, leadId, opportunityId, username
        );
        publishAfterCommit(() -> publishToDiscussionViewers(event));
        return discussions.findDiscussionSummary(discussionId, username);
    }

    @Transactional
    public List<DiscussionMessage> getMessages(String discussionId, boolean markRead) {
        requireAnyAccess();
        UUID discId = parseUuid(discussionId, "discussionId");
        requireDiscussionExists(discId);
        requireDiscussionAccess(discId);

        List<DiscussionMessage> messages = discussions.findMessages(discId);
        if (markRead) {
            markReadInternal(discId, AuditLogService.currentUsername());
        }
        return messages;
    }

    @Transactional
    public DiscussionMessage postMessage(String discussionId, String rawMessage) {
        requireAnyAccess();
        UUID discId = parseUuid(discussionId, "discussionId");
        requireDiscussionExists(discId);
        DiscussionRefs refs = requireDiscussionAccess(discId);

        String message = rawMessage == null ? "" : rawMessage.trim();
        if (message.isEmpty()) {
            throw ApiException.badRequest("Zpráva nesmí být prázdná.");
        }
        if (message.length() > 4000) {
            throw ApiException.badRequest("Zpráva může mít maximálně 4000 znaků.");
        }

        String username = AuditLogService.currentUsername();
        UUID msgId = insertMessage(discId, username, message);
        discussions.touchDiscussion(discId);
        markReadInternal(discId, username);

        audit.log("POST_DISCUSSION_MESSAGE", "discussion_messages", String.valueOf(msgId),
                Map.of("discussionId", discussionId));

        DiscussionEvent event = new DiscussionEvent(
                "MESSAGE_CREATED", discId, refs.leadId(), refs.opportunityId(), username
        );
        publishAfterCommit(() -> publishToDiscussionViewers(event));
        return discussions.findMessageById(msgId);
    }

    @Transactional
    public Map<String, Object> markRead(String discussionId) {
        requireAnyAccess();
        UUID discId = parseUuid(discussionId, "discussionId");
        requireDiscussionExists(discId);
        requireDiscussionAccess(discId);
        markReadInternal(discId, AuditLogService.currentUsername());
        return Map.of("discussionId", discussionId, "read", true);
    }

    private UUID insertMessage(UUID discussionId, String username, String message) {
        String fullName = users.findByUsername(username)
                .map(UserAccount::getFullName)
                .filter(s -> s != null && !s.isBlank())
                .orElse(username);
        return discussions.insertMessage(discussionId, username, fullName, message);
    }

    private void markReadInternal(UUID discussionId, String username) {
        discussions.upsertReadMarker(discussionId, username);
        DiscussionRefs refs = discussions.findDiscussionRefs(discussionId).orElse(new DiscussionRefs(null, null));
        publishAfterCommit(() -> eventPublisher.publishToUser(username, new DiscussionEvent(
                "DISCUSSION_READ", discussionId, refs.leadId(), refs.opportunityId(), username
        )));
    }

    private void publishToDiscussionViewers(DiscussionEvent event) {
        List<String> usernames = perms.findDiscussionViewers(event.leadId(), event.opportunityId());
        eventPublisher.publishToUsers(usernames, event);
    }

    private void publishAfterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }

    private void requireEntityExists(DiscussionEntityType type, UUID id) {
        if (!discussions.entityExists(type, id)) {
            throw ApiException.notFound("Záznam nebyl nalezen.");
        }
    }

    private void requireDiscussionExists(UUID discussionId) {
        if (!discussions.discussionExists(discussionId)) {
            throw ApiException.notFound("Diskuze nebyla nalezena.");
        }
    }

    private DiscussionRefs requireDiscussionAccess(UUID discussionId) {
        DiscussionRefs refs = discussions.findDiscussionRefs(discussionId)
                .orElseThrow(() -> ApiException.notFound("Diskuze nebyla nalezena."));
        if (!perms.canAccessDiscussion(refs.leadId(), refs.opportunityId())) {
            throw ApiException.forbidden("Nemáte oprávnění k této diskuzi.");
        }
        return refs;
    }

    private boolean canAccessEntityDiscussion(DiscussionEntityType type, UUID id) {
        return type == DiscussionEntityType.LEAD
                ? perms.canAccessDiscussion(id, null)
                : perms.canAccessDiscussion(null, id);
    }

    private void requireEntityDiscussionAccess(DiscussionEntityType type, UUID id) {
        if (!canAccessEntityDiscussion(type, id)) {
            throw ApiException.forbidden("Nemáte oprávnění k diskuzím tohoto záznamu.");
        }
    }

    private void requireEntityRead(DiscussionEntityType type) {
        String module = type == DiscussionEntityType.OPPORTUNITY ? "opportunities" : "leads";
        if (!perms.hasPermission(module, PermissionService.Action.READ)
                && !perms.hasPermission("opportunities", PermissionService.Action.READ)
                && !perms.hasPermission("leads", PermissionService.Action.READ)) {
            throw ApiException.forbidden("Nemáte oprávnění přistupovat k diskuzím.");
        }
    }

    private void requireAnyAccess() {
        if (!perms.hasPermission("opportunities", PermissionService.Action.READ)
                && !perms.hasPermission("leads", PermissionService.Action.READ)) {
            throw ApiException.forbidden("Nemáte oprávnění přistupovat k diskuzím.");
        }
    }

    private static UUID parseUuid(String raw, String label) {
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest("Neplatné UUID pro parametr '" + label + "'.");
        }
    }
}
