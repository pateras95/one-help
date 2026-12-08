package com.onehelp.backend.activity.repository;

import com.onehelp.backend.activity.entity.ActivityLog;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ActivityLogRepository extends JpaRepository<ActivityLog, UUID> {}
