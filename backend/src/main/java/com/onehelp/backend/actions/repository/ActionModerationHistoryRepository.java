package com.onehelp.backend.actions.repository;

import com.onehelp.backend.actions.entity.ActionModerationHistory;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Append-only — only ever inserted into, never updated. */
public interface ActionModerationHistoryRepository extends JpaRepository<ActionModerationHistory, UUID> {}
