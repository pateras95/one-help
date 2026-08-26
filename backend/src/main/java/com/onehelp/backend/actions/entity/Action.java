package com.onehelp.backend.actions.entity;

import com.onehelp.backend.common.persistence.StringListJsonConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * A single volunteering opportunity, owned by exactly one {@code Organization}
 * (ADR-4's organization-centric ownership model — {@code organizationId}, never
 * {@code organizerId}). {@code organizationId} is a raw foreign key (not a JPA
 * relationship), matching the same pattern already established on {@code Organization
 * .organizerUserId} — resolved into a safe {@code OrganizationPublicSummary}/
 * {@code OrganizationSummaryRef} only at the mapping layer.
 *
 * <p>No {@code registeredCount} column exists (ADR-5) — always computed live from
 * confirmed {@code participations} at read time; always {@code 0} until the
 * Participation phase exists (see docs/backend-discovery/api-actions.md § Capacity).
 *
 * <p>See docs/backend-architecture/database-schema.md § actions for the physical
 * schema this entity maps onto.
 */
@Entity
@Table(name = "actions")
@EntityListeners(AuditingEntityListener.class)
@Getter
@Setter
public class Action {

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", columnDefinition = "CHAR(36)", updatable = false, nullable = false)
    private UUID id;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "organization_id", columnDefinition = "CHAR(36)", nullable = false, updatable = false)
    private UUID organizationId;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 20)
    private ActionCategory category;

    @Column(name = "title_el", nullable = false, length = 200)
    private String titleEl;

    @Column(name = "title_en", nullable = false, length = 200)
    private String titleEn;

    @Column(name = "description_el", nullable = false, columnDefinition = "TEXT")
    private String descriptionEl;

    @Column(name = "description_en", nullable = false, columnDefinition = "TEXT")
    private String descriptionEn;

    @Column(name = "location_name_el", nullable = false, length = 200)
    private String locationNameEl;

    @Column(name = "location_name_en", nullable = false, length = 200)
    private String locationNameEn;

    @Column(name = "municipality_el", nullable = false, length = 120)
    private String municipalityEl;

    @Column(name = "municipality_en", nullable = false, length = 120)
    private String municipalityEn;

    @Column(name = "latitude")
    private Double latitude;

    @Column(name = "longitude")
    private Double longitude;

    @Column(name = "start_at", nullable = false)
    private Instant startAt;

    @Column(name = "end_at")
    private Instant endAt;

    @Column(name = "timezone", nullable = false, length = 50)
    private String timezone = "Europe/Athens";

    @Column(name = "capacity", nullable = false)
    private Integer capacity;

    @Enumerated(EnumType.STRING)
    @Column(name = "urgency", nullable = false, length = 10)
    private ActionUrgency urgency = ActionUrgency.NORMAL;

    @Convert(converter = StringListJsonConverter.class)
    @Column(name = "required_equipment_el", nullable = false, columnDefinition = "JSON")
    private List<String> requiredEquipmentEl = List.of();

    @Convert(converter = StringListJsonConverter.class)
    @Column(name = "required_equipment_en", nullable = false, columnDefinition = "JSON")
    private List<String> requiredEquipmentEn = List.of();

    @Enumerated(EnumType.STRING)
    @Column(name = "lifecycle_status", nullable = false, length = 20)
    private ActionLifecycleStatus lifecycleStatus = ActionLifecycleStatus.DRAFT;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    protected Action() {
        // required by JPA
    }

    public Action(UUID id, UUID organizationId) {
        this.id = id;
        this.organizationId = organizationId;
    }
}
