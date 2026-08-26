package com.onehelp.backend.actions.entity;

import com.onehelp.backend.common.persistence.StringListJsonConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.Getter;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.Subselect;
import org.hibernate.type.SqlTypes;

/**
 * Read-only projection of the {@code v_public_actions} database view (ADR-13) — the
 * single authoritative public-visibility policy: {@code lifecycle_status IN
 * ('PUBLISHED','CLOSED')} AND moderation {@code APPROVED} AND organization
 * {@code APPROVED}. Every public read of "is this action visible" goes through this
 * entity; no controller or service re-derives the boolean.
 *
 * <p>{@code @Subselect} (rather than {@code @Table}) lets Hibernate treat the
 * database view exactly like a regular read-only entity, including normal
 * paginated JPQL queries — a real {@code CREATE VIEW} still backs it
 * (V3__actions_schema.sql), this annotation only tells Hibernate how to read it.
 */
@Entity
@Subselect("select * from v_public_actions")
@Table(name = "v_public_actions")
@Immutable
@Getter
public class PublicActionView {

    @Id
    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "id", columnDefinition = "CHAR(36)")
    private UUID id;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "organization_id", columnDefinition = "CHAR(36)")
    private UUID organizationId;

    @Enumerated(EnumType.STRING)
    @Column(name = "category")
    private ActionCategory category;

    @Column(name = "title_el")
    private String titleEl;

    @Column(name = "title_en")
    private String titleEn;

    @Column(name = "description_el")
    private String descriptionEl;

    @Column(name = "description_en")
    private String descriptionEn;

    @Column(name = "location_name_el")
    private String locationNameEl;

    @Column(name = "location_name_en")
    private String locationNameEn;

    @Column(name = "municipality_el")
    private String municipalityEl;

    @Column(name = "municipality_en")
    private String municipalityEn;

    @Column(name = "latitude")
    private Double latitude;

    @Column(name = "longitude")
    private Double longitude;

    @Column(name = "start_at")
    private Instant startAt;

    @Column(name = "end_at")
    private Instant endAt;

    @Column(name = "timezone")
    private String timezone;

    @Column(name = "capacity")
    private Integer capacity;

    @Enumerated(EnumType.STRING)
    @Column(name = "urgency")
    private ActionUrgency urgency;

    @Enumerated(EnumType.STRING)
    @Column(name = "lifecycle_status")
    private ActionLifecycleStatus lifecycleStatus;

    @Convert(converter = StringListJsonConverter.class)
    @Column(name = "required_equipment_el")
    private List<String> requiredEquipmentEl;

    @Convert(converter = StringListJsonConverter.class)
    @Column(name = "required_equipment_en")
    private List<String> requiredEquipmentEn;

    /** Mapped only so {@code GET /actions?sort=createdAt,desc} ("newest first") has a
     * real chronological column to sort by — never exposed on any response DTO. */
    @Column(name = "created_at")
    private Instant createdAt;
}
