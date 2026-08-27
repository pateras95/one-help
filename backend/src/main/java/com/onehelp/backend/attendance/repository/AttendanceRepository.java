package com.onehelp.backend.attendance.repository;

import com.onehelp.backend.attendance.entity.Attendance;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface AttendanceRepository extends JpaRepository<Attendance, UUID> {

    Optional<Attendance> findByParticipationId(UUID participationId);

    boolean existsByParticipationId(UUID participationId);

    /** Batch lookup for "My Actions" / organizer participant list — avoids an N+1
     * per-participation attendance query (PART 9 — no N+1 attendance calls). */
    List<Attendance> findByParticipationIdIn(Collection<UUID> participationIds);

    Page<Attendance> findByActionId(UUID actionId, Pageable pageable);

    Page<Attendance> findByUserId(UUID userId, Pageable pageable);

    /** Row-locked read for check-out (transactions-and-integrity.md § Check-out) —
     * prevents a concurrent double-check-out of the same row. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Attendance a where a.id = :id")
    Optional<Attendance> findByIdForUpdate(@Param("id") UUID id);

    /** Organizer demotion cascade (transactions-and-integrity.md § Organizer demotion
     * cascade) — deletes only attendance rows for the demoted organizer's OWN actions.
     * Kept explicit for clarity/testability even though {@code participation_id ON
     * DELETE CASCADE} would also remove these rows as a side effect of the
     * participation cascade. */
    @Transactional
    void deleteByActionIdIn(Collection<UUID> actionIds);
}
