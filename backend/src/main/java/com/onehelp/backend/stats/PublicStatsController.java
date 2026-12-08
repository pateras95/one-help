package com.onehelp.backend.stats;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.Map;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Aggregate, anonymous numbers for the public home page ("together, so far").
 * Contains no personal data — only counts and total volunteer hours.
 */
@RestController
@RequestMapping("/api/v1/public")
@Tag(name = "Public stats", description = "Anonymous community totals")
public class PublicStatsController {

    private final EntityManager entityManager;

    public PublicStatsController(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @GetMapping("/stats")
    @Transactional(readOnly = true)
    @Operation(summary = "Community totals: volunteers, organizations, published actions, volunteer hours")
    public Map<String, Object> stats() {
        long volunteers = count("SELECT COUNT(*) FROM users WHERE role = 'VOLUNTEER' AND status = 'ACTIVE'");
        long organizations = count("SELECT COUNT(*) FROM organizations WHERE status = 'APPROVED'");
        long actions = count("SELECT COUNT(*) FROM v_public_actions");
        long attended = count("SELECT COUNT(*) FROM attendance");
        // Hours from check-in until check-out, or until the action's end when there was no
        // check-out; rows with neither are unknown and not counted. Capped at 16h each.
        Object raw = entityManager
                .createNativeQuery("SELECT COALESCE(SUM(LEAST(GREATEST(TIMESTAMPDIFF(MINUTE, at.checked_in_at,"
                        + " COALESCE(at.checked_out_at, a.end_at)), 0), 960)) / 60.0, 0)"
                        + " FROM attendance at JOIN actions a ON a.id = at.action_id"
                        + " WHERE COALESCE(at.checked_out_at, a.end_at) IS NOT NULL")
                .getSingleResult();
        double hours = raw == null ? 0 : new BigDecimal(raw.toString()).doubleValue();
        return Map.of(
                "volunteers", volunteers,
                "organizations", organizations,
                "actions", actions,
                "attendances", attended,
                "volunteerHours", Math.round(hours * 10) / 10.0);
    }

    private long count(String sql) {
        return ((Number) entityManager.createNativeQuery(sql).getSingleResult()).longValue();
    }
}
