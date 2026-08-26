package com.onehelp.backend.actions.repository;

import com.onehelp.backend.actions.entity.Action;
import com.onehelp.backend.actions.entity.ActionLifecycleStatus;
import com.onehelp.backend.actions.entity.ActionModerationStatus;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ActionRepository extends JpaRepository<Action, UUID> {

    List<Action> findByOrganizationId(UUID organizationId);

    long countByOrganizationId(UUID organizationId);

    /** Used by the organizer demotion cascade — the actual FK is also
     * {@code ON DELETE CASCADE} (defense in depth), but the count must be taken
     * *before* this runs, since the rows are gone afterward. Spring Data treats a
     * derived {@code deleteBy...} query as modifying automatically — no
     * {@code @Modifying} annotation needed (that annotation pairs with an explicit
     * {@code @Query}, not a derived method). */
    void deleteByOrganizationId(UUID organizationId);

    /** Row-locked read for lifecycle transitions (transactions-and-integrity.md
     * § Action lifecycle transition) — prevents two concurrent conflicting
     * transitions (e.g. cancel racing publish) on the same action. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Action a where a.id = :id")
    Optional<Action> findByIdForUpdate(@Param("id") UUID id);

    /**
     * Organizer's own action list (`GET /organizer/actions`) — scoped to their
     * organization, optional lifecycle-status filter.
     */
    @Query("select a from Action a where a.organizationId = :organizationId "
            + "and (:lifecycleStatus is null or a.lifecycleStatus = :lifecycleStatus)")
    Page<Action> findForOrganizer(
            @Param("organizationId") UUID organizationId,
            @Param("lifecycleStatus") ActionLifecycleStatus lifecycleStatus,
            Pageable pageable);

    /**
     * Admin action list (`GET /admin/actions`) — an implicit join against
     * {@code ActionModeration} (no mapped relationship exists between the two
     * entities, matching the "raw FK, no JPA relationship" pattern used throughout
     * this codebase) so moderation status can be filtered alongside lifecycle status
     * and free-text search.
     */
    @Query("select a from Action a, ActionModeration m where a.id = m.actionId "
            + "and (:moderationStatus is null or m.status = :moderationStatus) "
            + "and (:lifecycleStatus is null or a.lifecycleStatus = :lifecycleStatus) "
            + "and (:search is null or :search = '' "
            + "     or a.titleEl like concat('%', :search, '%') "
            + "     or a.titleEn like concat('%', :search, '%') "
            + "     or a.locationNameEl like concat('%', :search, '%') "
            + "     or a.locationNameEn like concat('%', :search, '%') "
            + "     or a.municipalityEl like concat('%', :search, '%') "
            + "     or a.municipalityEn like concat('%', :search, '%'))")
    Page<Action> searchForAdmin(
            @Param("moderationStatus") ActionModerationStatus moderationStatus,
            @Param("lifecycleStatus") ActionLifecycleStatus lifecycleStatus,
            @Param("search") String search,
            Pageable pageable);
}
