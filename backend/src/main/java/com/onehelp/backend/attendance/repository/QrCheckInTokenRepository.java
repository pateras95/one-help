package com.onehelp.backend.attendance.repository;

import com.onehelp.backend.attendance.entity.QrCheckInToken;
import java.util.Collection;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

public interface QrCheckInTokenRepository extends JpaRepository<QrCheckInToken, UUID> {

    /** Organizer demotion cascade — {@code qr_check_in_tokens} does NOT reference
     * {@code participations}, so unlike {@code attendance} it is never cleaned up as a
     * side effect of the participation cascade; this explicit call is the only thing
     * that removes it (transactions-and-integrity.md § Organizer demotion cascade). */
    @Transactional
    void deleteByActionIdIn(Collection<UUID> actionIds);
}
