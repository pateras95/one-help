package com.onehelp.backend.actions.repository;

import com.onehelp.backend.actions.entity.ActionCategory;
import com.onehelp.backend.actions.entity.PublicActionView;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Public discovery — every query here reads {@code v_public_actions} exclusively
 * (ADR-13), never the raw {@code actions} table, so a draft/cancelled/rejected/hidden
 * action or one belonging to a non-approved organization can never leak through the
 * public API.
 */
public interface PublicActionRepository extends JpaRepository<PublicActionView, UUID> {

    @Query("select a from PublicActionView a where "
            + "(:category is null or a.category = :category) "
            + "and (:search is null or :search = '' "
            + "     or a.titleEl like concat('%', :search, '%') "
            + "     or a.titleEn like concat('%', :search, '%') "
            + "     or a.locationNameEl like concat('%', :search, '%') "
            + "     or a.locationNameEn like concat('%', :search, '%') "
            + "     or a.municipalityEl like concat('%', :search, '%') "
            + "     or a.municipalityEn like concat('%', :search, '%')) "
            + "and (:dateFrom is null or a.startAt >= :dateFrom) "
            + "and (:dateTo is null or a.startAt <= :dateTo)")
    Page<PublicActionView> search(
            @Param("category") ActionCategory category,
            @Param("search") String search,
            @Param("dateFrom") Instant dateFrom,
            @Param("dateTo") Instant dateTo,
            Pageable pageable);
}
