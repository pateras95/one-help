package com.onehelp.backend.participation.service.impl;

import com.onehelp.backend.actions.entity.Action;
import com.onehelp.backend.actions.exception.ActionNotFoundException;
import com.onehelp.backend.actions.repository.ActionRepository;
import com.onehelp.backend.common.web.PageResponse;
import com.onehelp.backend.organizations.entity.Organization;
import com.onehelp.backend.organizations.exception.OrganizerOrganizationMissingException;
import com.onehelp.backend.organizations.repository.OrganizationRepository;
import com.onehelp.backend.participation.dto.OrganizerParticipantResponse;
import com.onehelp.backend.participation.entity.ParticipationStatus;
import com.onehelp.backend.participation.repository.ParticipationRepository;
import com.onehelp.backend.participation.service.OrganizerParticipantService;
import com.onehelp.backend.users.mapper.UserMapper;
import com.onehelp.backend.users.repository.UserRepository;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class OrganizerParticipantServiceImpl implements OrganizerParticipantService {

    private static final int MAX_PAGE_SIZE = 100;

    private final OrganizationRepository organizationRepository;
    private final ActionRepository actionRepository;
    private final ParticipationRepository participationRepository;
    private final UserRepository userRepository;
    private final UserMapper userMapper;

    public OrganizerParticipantServiceImpl(
            OrganizationRepository organizationRepository,
            ActionRepository actionRepository,
            ParticipationRepository participationRepository,
            UserRepository userRepository,
            UserMapper userMapper) {
        this.organizationRepository = organizationRepository;
        this.actionRepository = actionRepository;
        this.participationRepository = participationRepository;
        this.userRepository = userRepository;
        this.userMapper = userMapper;
    }

    @Override
    public PageResponse<OrganizerParticipantResponse> list(
            UUID organizerUserId, UUID actionId, ParticipationStatus status, Pageable pageable) {
        Organization organization = organizationRepository
                .findByOrganizerUserId(organizerUserId)
                .orElseThrow(OrganizerOrganizationMissingException::new);

        // Direct ids never establish ownership (security-and-authentication.md) — an
        // action that exists but belongs to a different organization is 404, not 403,
        // the same policy every other organizer-scoped Action endpoint already uses.
        Action action = actionRepository
                .findById(actionId)
                .filter(candidate -> candidate.getOrganizationId().equals(organization.getId()))
                .orElseThrow(ActionNotFoundException::new);

        Pageable clamped = pageable.getPageSize() > MAX_PAGE_SIZE
                ? PageRequest.of(pageable.getPageNumber(), MAX_PAGE_SIZE, pageable.getSort())
                : pageable;

        return PageResponse.of(participationRepository
                .findForAction(action.getId(), status, clamped)
                .map(participation -> new OrganizerParticipantResponse(
                        participation.getId(),
                        participation.getStatus(),
                        participation.getJoinedAt(),
                        participation.getCancelledAt(),
                        userRepository.findById(participation.getUserId()).map(userMapper::toSummary).orElse(null))));
    }
}
