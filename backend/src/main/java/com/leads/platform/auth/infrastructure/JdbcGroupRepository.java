package com.leads.platform.auth.infrastructure;

import com.leads.platform.auth.domain.CrmGroup;
import com.leads.platform.auth.domain.GroupRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
public class JdbcGroupRepository implements GroupRepository {
    private final JdbcTemplate jdbc;

    public JdbcGroupRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Map<String, Object>> findAllWithLeadCount(boolean canSeeAllLeads, String leadVisibilitySql, String username) {
        if (canSeeAllLeads) {
            return jdbc.queryForList(
                    "SELECT g.id::text, g.name, g.description, g.created_at AS \"createdAt\", g.updated_at AS \"updatedAt\", " +
                            "       (SELECT COUNT(*) FROM lead_groups lg WHERE lg.group_id = g.id) AS \"leadCount\" " +
                            "FROM crm_groups g ORDER BY g.name"
            );
        }
        return jdbc.queryForList(
                "SELECT g.id::text, g.name, g.description, g.created_at AS \"createdAt\", g.updated_at AS \"updatedAt\", " +
                        "       (SELECT COUNT(*) FROM lead_groups lg JOIN leads l ON l.id = lg.lead_id " +
                        "        WHERE lg.group_id = g.id AND " + leadVisibilitySql + ") AS \"leadCount\" " +
                        "FROM crm_groups g ORDER BY g.name",
                username, username
        );
    }

    @Override
    public Optional<CrmGroup> findById(UUID id) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id::text, name, description, created_at, updated_at FROM crm_groups WHERE id = ?",
                id
        );
        if (rows.isEmpty()) return Optional.empty();
        Map<String, Object> r = rows.get(0);
        return Optional.of(new CrmGroup(
                UUID.fromString(String.valueOf(r.get("id"))),
                String.valueOf(r.get("name")),
                r.get("description") != null ? String.valueOf(r.get("description")) : null,
                toInstant(r.get("created_at")),
                toInstant(r.get("updated_at"))
        ));
    }

    @Override
    public boolean existsById(UUID id) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM crm_groups WHERE id = ?)", Boolean.class, id
        );
        return Boolean.TRUE.equals(exists);
    }

    @Override
    public UUID insert(CrmGroup group) {
        return jdbc.queryForObject(
                "INSERT INTO crm_groups (name, description) VALUES (?, ?) RETURNING id",
                UUID.class, group.getName(), group.getDescription()
        );
    }

    @Override
    public void update(CrmGroup group) {
        jdbc.update(
                "UPDATE crm_groups SET name = ?, description = ?, updated_at = NOW() WHERE id = ?",
                group.getName(), group.getDescription(), group.getId()
        );
    }

    @Override
    public void deleteById(UUID id) {
        jdbc.update("DELETE FROM crm_groups WHERE id = ?", id);
    }

    @Override
    public void replaceMembers(UUID groupId, List<UUID> userIds) {
        jdbc.update("DELETE FROM group_members WHERE group_id = ?", groupId);
        for (UUID uid : userIds) {
            jdbc.update(
                    "INSERT INTO group_members (group_id, user_id) VALUES (?, ?) ON CONFLICT DO NOTHING",
                    groupId, uid
            );
        }
    }

    @Override
    public void addMember(UUID groupId, UUID userId) {
        jdbc.update(
                "INSERT INTO group_members (group_id, user_id) VALUES (?, ?) ON CONFLICT DO NOTHING",
                groupId, userId
        );
    }

    @Override
    public void removeMember(UUID groupId, UUID userId) {
        jdbc.update(
                "DELETE FROM group_members WHERE group_id = ? AND user_id = ?",
                groupId, userId
        );
    }

    @Override
    public List<Map<String, Object>> findMembers(UUID groupId) {
        return jdbc.queryForList(
                "SELECT u.id::text, u.username, u.full_name AS \"fullName\", u.email " +
                        "FROM app_users u " +
                        "JOIN group_members gm ON gm.user_id = u.id " +
                        "WHERE gm.group_id = ? " +
                        "ORDER BY u.full_name, u.username",
                groupId
        );
    }

    @Override
    public List<Map<String, Object>> findGroupLeads(UUID groupId, boolean canSeeAllLeads, String leadVisibilitySql, String username) {
        if (canSeeAllLeads) {
            return jdbc.queryForList(
                    "SELECT l.id::text, l.title, l.company_name AS \"companyName\", l.status, lg.assigned_at AS \"assignedAt\" " +
                            "FROM leads l " +
                            "JOIN lead_groups lg ON lg.lead_id = l.id " +
                            "WHERE lg.group_id = ? " +
                            "ORDER BY l.title",
                    groupId
            );
        }
        return jdbc.queryForList(
                "SELECT l.id::text, l.title, l.company_name AS \"companyName\", l.status, lg.assigned_at AS \"assignedAt\" " +
                        "FROM leads l " +
                        "JOIN lead_groups lg ON lg.lead_id = l.id " +
                        "WHERE lg.group_id = ? AND " + leadVisibilitySql +
                        " ORDER BY l.title",
                groupId, username, username
        );
    }

    @Override
    public void replaceGroupLeads(UUID groupId, List<UUID> leadIds, boolean canSeeAllLeads, String leadVisibilitySql, String username) {
        if (canSeeAllLeads) {
            jdbc.update("DELETE FROM lead_groups WHERE group_id = ?", groupId);
        } else {
            jdbc.update(
                    "DELETE FROM lead_groups lg USING leads l " +
                            "WHERE lg.lead_id = l.id AND lg.group_id = ? AND " + leadVisibilitySql,
                    groupId, username, username
            );
        }
        for (UUID lid : leadIds) {
            jdbc.update(
                    "INSERT INTO lead_groups (lead_id, group_id) VALUES (?, ?) ON CONFLICT DO NOTHING",
                    lid, groupId
            );
        }
    }

    @Override
    public List<Map<String, Object>> findLeadGroups(UUID leadId) {
        return jdbc.queryForList(
                "SELECT g.id::text, g.name, g.description, lg.assigned_at AS \"assignedAt\" " +
                        "FROM crm_groups g " +
                        "JOIN lead_groups lg ON lg.group_id = g.id " +
                        "WHERE lg.lead_id = ? " +
                        "ORDER BY g.name",
                leadId
        );
    }

    @Override
    public boolean leadExists(UUID leadId) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM leads WHERE id = ?)", Boolean.class, leadId
        );
        return Boolean.TRUE.equals(exists);
    }

    @Override
    public void replaceLeadGroups(UUID leadId, List<UUID> groupIds) {
        jdbc.update("DELETE FROM lead_groups WHERE lead_id = ?", leadId);
        for (UUID gid : groupIds) {
            jdbc.update(
                    "INSERT INTO lead_groups (lead_id, group_id) VALUES (?, ?) ON CONFLICT DO NOTHING",
                    leadId, gid
            );
        }
    }

    @Override
    public List<Map<String, Object>> findOpportunityGroups(UUID opportunityId) {
        return jdbc.queryForList(
                "SELECT DISTINCT g.id::text, g.name, g.description " +
                        "FROM crm_groups g " +
                        "WHERE g.id IN (SELECT og.group_id FROM opportunity_groups og WHERE og.opportunity_id = ?) " +
                        "   OR g.id IN (SELECT lg.group_id FROM lead_groups lg " +
                        "               JOIN opportunities o ON o.source_lead_id = lg.lead_id " +
                        "               WHERE o.id = ?) " +
                        "ORDER BY g.name",
                opportunityId, opportunityId
        );
    }

    @Override
    public boolean opportunityExists(UUID opportunityId) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM opportunities WHERE id = ?)", Boolean.class, opportunityId
        );
        return Boolean.TRUE.equals(exists);
    }

    @Override
    public void replaceOpportunityGroups(UUID opportunityId, List<UUID> groupIds) {
        jdbc.update("DELETE FROM opportunity_groups WHERE opportunity_id = ?", opportunityId);
        for (UUID gid : groupIds) {
            jdbc.update(
                    "INSERT INTO opportunity_groups (opportunity_id, group_id) VALUES (?, ?) ON CONFLICT DO NOTHING",
                    opportunityId, gid
            );
        }
    }

    private static Instant toInstant(Object v) {
        if (v instanceof Timestamp ts) return ts.toInstant();
        if (v instanceof Instant i) return i;
        return null;
    }
}
