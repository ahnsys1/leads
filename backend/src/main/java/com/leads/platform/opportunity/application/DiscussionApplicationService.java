package com.leads.platform.opportunity.application;

import com.leads.platform.auth.application.PermissionService;
import com.leads.platform.auth.domain.UserAccount;
import com.leads.platform.auth.domain.UserRepository;
import com.leads.platform.common.ApiException;
import com.leads.platform.common.AuditLogService;
import com.leads.platform.opportunity.domain.DiscussionEntityType;
import com.leads.platform.opportunity.domain.DiscussionEvent;
import com.leads.platform.opportunity.domain.DiscussionEventPublisher;
import com.leads.platform.opportunity.domain.DiscussionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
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

    public Map<String, Map<String, Object>> getStatus(String entityType, List<String> entityIds) {
        DiscussionEntityType type = DiscussionEntityType.parse(entityType);
        requireEntityRead(type);

        Map<String, Map<String, Object>> result = new LinkedHashMap<>();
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
            List<Map<String, Object>> threads = discussions.findDiscussionsForEntity(type, id, username);
            long msgCount = 0;
            long unreadCount = 0;
            Instant lastAt = null;
            for (Map<String, Object> t : threads) {
                msgCount += ((Number) t.get("messageCount")).longValue();
                unreadCount += ((Number) t.get("unreadCount")).longValue();
                Instant tAt = toInstant(t.get("lastMessageAt"));
                if (tAt != null && (lastAt == null || tAt.isAfter(lastAt))) {
                    lastAt = tAt;
                }
            }
            Map<String, Object> status = new LinkedHashMap<>();
            status.put("entityId", id.toString());
            status.put("discussionCount", (long) threads.size());
            status.put("messageCount", msgCount);
            status.put("unreadCount", unreadCount);
            status.put("hasUnread", unreadCount > 0);
            status.put("lastMessageAt", lastAt);
            result.put(id.toString(), status);
        }
        return result;
    }

    public List<Map<String, Object>> listDiscussions(String entityType, String entityId) {
        DiscussionEntityType type = DiscussionEntityType.parse(entityType);
        requireEntityRead(type);
        UUID id = parseUuid(entityId, "entityId");
        requireEntityExists(type, id);
        return discussions.findDiscussionsForEntity(type, id, AuditLogService.currentUsername());
    }

    @Transactional
    public Map<String, Object> createDiscussion(String entityType,
                                                String entityId,
                                                String rawTitle,
                                                String rawInitialMessage) {
        DiscussionEntityType type = DiscussionEntityType.parse(entityType);
        requireEntityRead(type);
        UUID id = parseUuid(entityId, "entityId");
        requireEntityExists(type, id);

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

        eventPublisher.publishToAll(new DiscussionEvent(
                "DISCUSSION_CREATED", discussionId, leadId, opportunityId, username
        ));
        return discussions.findDiscussionSummary(discussionId, username);
    }

    @Transactional
    public List<Map<String, Object>> getMessages(String discussionId, boolean markRead) {
        requireAnyAccess();
        UUID discId = parseUuid(discussionId, "discussionId");
        requireDiscussionExists(discId);

        List<Map<String, Object>> messages = discussions.findMessages(discId);
        if (markRead) {
            markReadInternal(discId, AuditLogService.currentUsername());
        }
        return messages;
    }

    @Transactional
    public Map<String, Object> postMessage(String discussionId, String rawMessage) {
        requireAnyAccess();
        UUID discId = parseUuid(discussionId, "discussionId");
        requireDiscussionExists(discId);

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

        Map<String, Object> refs = discussions.findDiscussionRefs(discId);
        eventPublisher.publishToAll(new DiscussionEvent(
                "MESSAGE_CREATED",
                discId,
                toUuidOrNull(refs.get("leadId")),
                toUuidOrNull(refs.get("opportunityId")),
                username
        ));
        return discussions.findMessageById(msgId);
    }

    @Transactional
    public Map<String, Object> markRead(String discussionId) {
        requireAnyAccess();
        UUID discId = parseUuid(discussionId, "discussionId");
        requireDiscussionExists(discId);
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
        Map<String, Object> refs = discussions.findDiscussionRefs(discussionId);
        eventPublisher.publishToUser(username, new DiscussionEvent(
                "DISCUSSION_READ",
                discussionId,
                toUuidOrNull(refs.get("leadId")),
                toUuidOrNull(refs.get("opportunityId")),
                username
        ));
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

    private static UUID toUuidOrNull(Object v) {
        if (v == null) return null;
        String s = String.valueOf(v).trim();
        return s.isEmpty() ? null : UUID.fromString(s);
    }

    private static Instant toInstant(Object v) {
        if (v instanceof Timestamp ts) return ts.toInstant();
        if (v instanceof Instant i) return i;
        return null;
    }
}
