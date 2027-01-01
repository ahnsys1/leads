package com.leads.platform.opportunity.infrastructure;

import com.leads.platform.opportunity.domain.DiscussionEntityType;
import com.leads.platform.opportunity.domain.DiscussionMessage;
import com.leads.platform.opportunity.domain.DiscussionRefs;
import com.leads.platform.opportunity.domain.DiscussionRepository;
import com.leads.platform.opportunity.domain.DiscussionSummary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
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
    public List<DiscussionSummary> findDiscussionsForEntity(DiscussionEntityType type, UUID entityId, String username) {
        if (type == DiscussionEntityType.OPPORTUNITY) {
            Optional<UUID> sourceLeadId = findSourceLeadId(entityId);
            if (sourceLeadId.isPresent()) {
                return jdbc.query(
                        BASE_DISCUSSION_SELECT +
                                "WHERE d.opportunity_id = ? OR d.lead_id = ? " +
                                "GROUP BY d.id, r.last_read_at " +
                                "ORDER BY COALESCE(MAX(m.created_at), d.updated_at) DESC, d.created_at DESC",
                        JdbcDiscussionRepository::mapSummary,
                        username, username, username, entityId, sourceLeadId.get()
                );
            }
            return jdbc.query(
                    BASE_DISCUSSION_SELECT +
                            "WHERE d.opportunity_id = ? " +
                            "GROUP BY d.id, r.last_read_at " +
                            "ORDER BY COALESCE(MAX(m.created_at), d.updated_at) DESC, d.created_at DESC",
                    JdbcDiscussionRepository::mapSummary,
                    username, username, username, entityId
            );
        }

        return jdbc.query(
                BASE_DISCUSSION_SELECT +
                        "WHERE d.lead_id = ? " +
                        "   OR d.opportunity_id IN (SELECT id FROM opportunities WHERE source_lead_id = ?) " +
                        "GROUP BY d.id, r.last_read_at " +
                        "ORDER BY COALESCE(MAX(m.created_at), d.updated_at) DESC, d.created_at DESC",
                JdbcDiscussionRepository::mapSummary,
                username, username, username, entityId, entityId
        );
    }

    @Override
    public DiscussionSummary findDiscussionSummary(UUID discussionId, String username) {
        return jdbc.queryForObject(
                BASE_DISCUSSION_SELECT +
                        "WHERE d.id = ? " +
                        "GROUP BY d.id, r.last_read_at",
                JdbcDiscussionRepository::mapSummary,
                username, username, username, discussionId
        );
    }

    @Override
    public Optional<DiscussionRefs> findDiscussionRefs(UUID discussionId) {
        List<DiscussionRefs> rows = jdbc.query(
                "SELECT lead_id::text AS \"leadId\", opportunity_id::text AS \"opportunityId\" FROM discussions WHERE id = ?",
                (rs, rowNum) -> new DiscussionRefs(
                        toUuid(rs.getString("leadId")),
                        toUuid(rs.getString("opportunityId"))
                ),
                discussionId
        );
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    @Override
    public UUID insertDiscussion(String title, UUID leadId, UUID opportunityId, String createdBy) {
        return jdbc.queryForObject(
                "INSERT INTO discussions (title, lead_id, opportunity_id, created_by) VALUES (?, ?, ?, ?) RETURNING id",
                UUID.class, title, leadId, opportunityId, createdBy
        );
    }

    @Override
    public List<DiscussionMessage> findMessages(UUID discussionId) {
        return jdbc.query(
                "SELECT id::text, discussion_id::text AS \"discussionId\", " +
                        "       author_username AS \"authorUsername\", author_full_name AS \"authorFullName\", " +
                        "       message, created_at AS \"createdAt\" " +
                        "FROM discussion_messages " +
                        "WHERE discussion_id = ? " +
                        "ORDER BY created_at ASC, id ASC",
                JdbcDiscussionRepository::mapMessage,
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
    public DiscussionMessage findMessageById(UUID messageId) {
        return jdbc.queryForObject(
                "SELECT id::text, discussion_id::text AS \"discussionId\", " +
                        "       author_username AS \"authorUsername\", author_full_name AS \"authorFullName\", " +
                        "       message, created_at AS \"createdAt\" " +
                        "FROM discussion_messages WHERE id = ?",
                JdbcDiscussionRepository::mapMessage,
                messageId
        );
    }

    private static DiscussionSummary mapSummary(ResultSet rs, int rowNum) throws SQLException {
        return new DiscussionSummary(
                rs.getString("id"),
                rs.getString("title"),
                rs.getString("leadId"),
                rs.getString("opportunityId"),
                rs.getString("createdBy"),
                toInstant(rs.getTimestamp("createdAt")),
                toInstant(rs.getTimestamp("updatedAt")),
                rs.getLong("messageCount"),
                rs.getLong("unreadCount"),
                rs.getBoolean("hasUnread"),
                toInstant(rs.getTimestamp("lastMessageAt"))
        );
    }

    private static DiscussionMessage mapMessage(ResultSet rs, int rowNum) throws SQLException {
        return new DiscussionMessage(
                rs.getString("id"),
                rs.getString("discussionId"),
                rs.getString("authorUsername"),
                rs.getString("authorFullName"),
                rs.getString("message"),
                toInstant(rs.getTimestamp("createdAt"))
        );
    }

    private static Instant toInstant(Timestamp ts) {
        return ts != null ? ts.toInstant() : null;
    }

    private static UUID toUuid(String raw) {
        return raw == null || raw.isBlank() ? null : UUID.fromString(raw.trim());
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
