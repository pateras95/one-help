package com.onehelp.backend.actions.repository;

import com.onehelp.backend.actions.entity.ActionModeration;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ActionModerationRepository extends JpaRepository<ActionModeration, UUID> {

    /** Row-locked read for moderation transitions (transactions-and-integrity.md
     * § Action moderation transition) — prevents two concurrent moderation decisions
     * on the same action from both proceeding from a stale "from" state. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from ActionModeration m where m.actionId = :actionId")
    Optional<ActionModeration> findByIdForUpdate(@Param("actionId") UUID actionId);
}
