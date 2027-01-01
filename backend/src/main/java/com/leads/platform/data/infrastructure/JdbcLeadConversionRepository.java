package com.leads.platform.data.infrastructure;

import com.leads.platform.data.domain.LeadConversionCommand;
import com.leads.platform.data.domain.LeadConversionRepository;
import com.leads.platform.data.domain.LeadConversionResult;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public class JdbcLeadConversionRepository implements LeadConversionRepository {
    private final JdbcTemplate jdbc;

    public JdbcLeadConversionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public LeadConversionResult convert(LeadConversionCommand command) {
        UUID accountId = jdbc.queryForObject(
                "INSERT INTO accounts (name, phone, owner_username, notes) VALUES (?, ?, ?, ?) RETURNING id",
                UUID.class, command.companyName(), command.phone(), command.owner(),
                "Vytvořeno konverzí z leadu: " + command.leadTitle()
        );

        UUID contactId = jdbc.queryForObject(
                "INSERT INTO contacts (first_name, last_name, full_name, email, phone, account_id, owner_username, notes) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?) RETURNING id",
                UUID.class, command.firstName(), command.lastName(),
                (command.firstName() + " " + command.lastName()).trim(),
                command.email(), command.phone(), accountId, command.owner(),
                "Vytvořeno konverzí z leadu: " + command.leadTitle()
        );

        UUID opportunityId = jdbc.queryForObject(
                "INSERT INTO opportunities (name, amount, currency, stage_code, probability, expected_close, account_id, contact_id, source_lead_id, owner_username, notes) " +
                        "VALUES (?, ?, 'CZK', 'QUALIFIED', 25, ?, ?, ?, ?::uuid, ?, ?) RETURNING id",
                UUID.class, command.opportunityName(), command.amount(), command.expectedClose(),
                accountId, contactId, command.leadId(), command.owner(), command.notes()
        );

        // Inherit all groups assigned to the source lead so the same groups have permission on the opportunity
        jdbc.update(
                "INSERT INTO opportunity_groups (opportunity_id, group_id) " +
                        "SELECT ?, lg.group_id FROM lead_groups lg WHERE lg.lead_id = ?::uuid " +
                        "ON CONFLICT DO NOTHING",
                opportunityId, command.leadId()
        );

        jdbc.update(
                "UPDATE activities SET opportunity_id = ?, account_id = ? WHERE lead_id = ?::uuid",
                opportunityId, accountId, command.leadId()
        );
        jdbc.update(
                "UPDATE discussions SET opportunity_id = ? WHERE lead_id = ?::uuid AND opportunity_id IS NULL",
                opportunityId, command.leadId()
        );
        jdbc.update(
                "UPDATE leads SET status = 'CONVERTED', converted = TRUE, updated_at = NOW() WHERE id = ?::uuid",
                command.leadId()
        );

        return new LeadConversionResult(accountId, contactId, opportunityId);
    }
}
