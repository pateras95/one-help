package com.onehelp.backend.participation.repository;

import com.onehelp.backend.participation.entity.Participation;
import com.onehelp.backend.participation.entity.ParticipationStatus;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface ParticipationRepository extends JpaRepository<Participation, UUID> {

    boolean existsByUserIdAndActionIdAndStatus(UUID userId, UUID actionId, ParticipationStatus status);

    /** Backs the live {@code registeredCount} computation everywhere (ADR-5) — never
     * a denormalized counter column. */
    long countByActionIdAndStatus(UUID actionId, ParticipationStatus status);

    Optional<Participation> findByUserIdAndActionIdAndStatus(UUID userId, UUID actionId, ParticipationStatus status);

    Optional<Participation> findTopByUserIdAndActionIdAndStatusOrderByCancelledAtDesc(
            UUID userId, UUID actionId, ParticipationStatus status);

    /** Locks the confirmed row for cancellation (transactions-and-integrity.md
     * § Participation cancellation) — guards a concurrent duplicate-cancel, though the
     * operation is naturally idempotent-safe even without it. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Participation p where p.userId = :userId and p.actionId = :actionId and p.status = :status")
    Optional<Participation> findForUpdate(
            @Param("userId") UUID userId, @Param("actionId") UUID actionId, @Param("status") ParticipationStatus status);

    /** Locks a participation row by its own id for the duration of a check-in
     * (transactions-and-integrity.md § QR / manual check-in) — held from the
     * "no existing attendance row" check through the attendance insert, so two
     * concurrent check-in attempts for the same participation (double-tap, or a
     * manual/QR race) cannot both pass the duplicate-check-in guard. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Participation p where p.id = :id")
    Optional<Participation> findByIdForUpdate(@Param("id") UUID id);

    @Query("select p from Participation p where p.userId = :userId and (:status is null or p.status = :status)")
    Page<Participation> findForUser(
            @Param("userId") UUID userId, @Param("status") ParticipationStatus status, Pageable pageable);

    @Query("select p from Participation p where p.actionId = :actionId and (:status is null or p.status = :status)")
    Page<Participation> findForAction(
            @Param("actionId") UUID actionId, @Param("status") ParticipationStatus status, Pageable pageable);

    /** Organizer demotion cascade (transactions-and-integrity.md § Organizer demotion
     * cascade) — deletes only the participations belonging to the demoted organizer's
     * OWN actions; a volunteer's participation history in any other organization's
     * actions is a different, untouched set of {@code action_id}s.
     *
     * <p>{@code @Transactional} is declared explicitly here (unlike the derived
     * {@code deleteBy...} methods elsewhere in this codebase, which rely solely on
     * their caller already being transactional) because a bulk delete-by-query issues
     * a {@code remove()} per matched row and therefore always needs a writable
     * transaction of its own — this makes the method safe to call standalone too. */
    @Transactional
    void deleteByActionIdIn(Collection<UUID> actionIds);
}
