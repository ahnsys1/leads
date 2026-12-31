package com.leads.platform.opportunity.infrastructure;

import com.leads.platform.opportunity.domain.DiscussionEntityType;
import com.leads.platform.opportunity.domain.DiscussionRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
public class JdbcDiscussionRepository implements DiscussionRepository {
    private static final String BASE_DISCUSSION_SELECT =
            "SELECT d.id::text, d.title, d.lead_id::text AS \"leadId\", " +
                    "       d.opportunity_id::text AS \"opportunityId\", " +
                    "       d.created_by AS \"createdBy\", d.created_at AS \"createdAt\", d.updated_at AS \"updatedAt\", " +
                    "       COUNT(m.id) AS \"messageCount\", " +
                    "       COUNT(m.id) FILTER (WHERE m.author_username <> ? AND (r.last_read_at IS NULL OR m.created_at > r.last_read_at)) AS \"unreadCount\", " +
                    "       (COUNT(m.id) FILTER (WHERE m.author_username <> ? AND (r.last_read_at IS NULL OR m.created_at > r.last_read_at)) > 0) AS \"hasUnread\", " +
                    "       MAX(m.created_at) AS \"lastMessageAt\" " +
                    "FROM discussions d " +
                    "LEFT JOIN discussion_messages m ON m.discussion_id = d.id " +
                    "LEFT JOIN discussion_reads r ON r.discussion_id = d.id AND r.username = ? ";

    private final JdbcTemplate jdbc;

    public JdbcDiscussionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean entityExists(DiscussionEntityType type, UUID id) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM " + type.tableName() + " WHERE id = ?)",
                Boolean.class, id
        );
        return Boolean.TRUE.equals(exists);
    }

    @Override
    public boolean discussionExists(UUID discussionId) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM discussions WHERE id = ?)",
                Boolean.class, discussionId
        );
        return Boolean.TRUE.equals(exists);
    }

    @Override
    public Optional<UUID> findSourceLeadId(UUID opportunityId) {
        List<UUID> rows = jdbc.query(
                "SELECT source_lead_id FROM opportunities WHERE id = ?",
                (rs, rowNum) -> {
                    String s = rs.getString("source_lead_id");
                    return s != null ? UUID.fromString(s) : null;
                },
                opportunityId
        );
        if (rows.isEmpty() || rows.get(0) == null) return Optional.empty();
        return Optional.of(rows.get(0));
    }

    @Override
    public Optional<UUID> findFirstOpportunityIdByLead(UUID leadId) {
        List<UUID> rows = jdbc.query(
                "SELECT id FROM opportunities WHERE source_lead_id = ? ORDER BY created_at ASC LIMIT 1",
                (rs, rowNum) -> UUID.fromString(rs.getString("id")),
                leadId
        );
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    @Override
    public List<Map<String, Object>> findDiscussionsForEntity(DiscussionEntityType type, UUID entityId, String username) {
        if (type == DiscussionEntityType.OPPORTUNITY) {
            Optional<UUID> sourceLeadId = findSourceLeadId(entityId);
            if (sourceLeadId.isPresent()) {
                return jdbc.queryForList(
                        BASE_DISCUSSION_SELECT +
                                "WHERE d.opportunity_id = ? OR d.lead_id = ? " +
                                "GROUP BY d.id, r.last_read_at " +
                                "ORDER BY COALESCE(MAX(m.created_at), d.updated_at) DESC, d.created_at DESC",
                        username, username, username, entityId, sourceLeadId.get()
                );
            }
            return jdbc.queryForList(
                    BASE_DISCUSSION_SELECT +
                            "WHERE d.opportunity_id = ? " +
                            "GROUP BY d.id, r.last_read_at " +
                            "ORDER BY COALESCE(MAX(m.created_at), d.updated_at) DESC, d.created_at DESC",
                    username, username, username, entityId
            );
        }

        return jdbc.queryForList(
                BASE_DISCUSSION_SELECT +
                        "WHERE d.lead_id = ? " +
                        "   OR d.opportunity_id IN (SELECT id FROM opportunities WHERE source_lead_id = ?) " +
                        "GROUP BY d.id, r.last_read_at " +
                        "ORDER BY COALESCE(MAX(m.created_at), d.updated_at) DESC, d.created_at DESC",
                username, username, username, entityId, entityId
        );
    }

    @Override
    public Map<String, Object> findDiscussionSummary(UUID discussionId, String username) {
        return jdbc.queryForMap(
                BASE_DISCUSSION_SELECT +
                        "WHERE d.id = ? " +
                        "GROUP BY d.id, r.last_read_at",
                username, username, username, discussionId
        );
    }

    @Override
    public Map<String, Object> findDiscussionRefs(UUID discussionId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT lead_id::text AS \"leadId\", opportunity_id::text AS \"opportunityId\" FROM discussions WHERE id = ?",
                discussionId
        );
        return rows.isEmpty() ? Map.of() : rows.get(0);
    }

    @Override
    public UUID insertDiscussion(String title, UUID leadId, UUID opportunityId, String createdBy) {
        return jdbc.queryForObject(
                "INSERT INTO discussions (title, lead_id, opportunity_id, created_by) VALUES (?, ?, ?, ?) RETURNING id",
                UUID.class, title, leadId, opportunityId, createdBy
        );
    }

    @Override
    public List<Map<String, Object>> findMessages(UUID discussionId) {
        return jdbc.queryForList(
                "SELECT id::text, discussion_id::text AS \"discussionId\", " +
                        "       author_username AS \"authorUsername\", author_full_name AS \"authorFullName\", " +
                        "       message, created_at AS \"createdAt\" " +
                        "FROM discussion_messages " +
                        "WHERE discussion_id = ? " +
                        "ORDER BY created_at ASC, id ASC",
                discussionId
        );
    }

    @Override
    public UUID insertMessage(UUID discussionId, String authorUsername, String authorFullName, String message) {
        return jdbc.queryForObject(
                "INSERT INTO discussion_messages (discussion_id, author_username, author_full_name, message) " +
                        "VALUES (?, ?, ?, ?) RETURNING id",
                UUID.class, discussionId, authorUsername, authorFullName, message
        );
    }

    @Override
    public Map<String, Object> findMessageById(UUID messageId) {
        return jdbc.queryForMap(
                "SELECT id::text, discussion_id::text AS \"discussionId\", " +
                        "       author_username AS \"authorUsername\", author_full_name AS \"authorFullName\", " +
                        "       message, created_at AS \"createdAt\" " +
                        "FROM discussion_messages WHERE id = ?",
                messageId
        );
    }

    @Override
    public void touchDiscussion(UUID discussionId) {
        jdbc.update("UPDATE discussions SET updated_at = NOW() WHERE id = ?", discussionId);
    }

    @Override
    public void upsertReadMarker(UUID discussionId, String username) {
        jdbc.update(
                "INSERT INTO discussion_reads (discussion_id, username, last_read_at) " +
                        "VALUES (?, ?, NOW()) " +
                        "ON CONFLICT (discussion_id, username) DO UPDATE SET last_read_at = NOW()",
                discussionId, username
        );
    }
}
