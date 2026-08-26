package com.onehelp.backend.participation.mapper;

import com.onehelp.backend.participation.dto.ParticipationResponse;
import com.onehelp.backend.participation.entity.Participation;
import org.springframework.stereotype.Component;

/** Hand-written (trivial one-to-one field copy — not worth a MapStruct interface). */
@Component
public class ParticipationMapper {

    public ParticipationResponse toResponse(Participation participation) {
        return new ParticipationResponse(
                participation.getId(),
                participation.getActionId(),
                participation.getStatus(),
                participation.getJoinedAt(),
                participation.getCancelledAt());
    }
}
