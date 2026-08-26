package com.onehelp.backend.actions.service.impl;

import com.onehelp.backend.actions.dto.ActionDetailsResponse;
import com.onehelp.backend.actions.dto.ActionSummaryResponse;
import com.onehelp.backend.actions.entity.ActionCategory;
import com.onehelp.backend.actions.exception.ActionNotFoundException;
import com.onehelp.backend.actions.mapper.ActionMapper;
import com.onehelp.backend.actions.repository.PublicActionRepository;
import com.onehelp.backend.actions.service.ActionService;
import com.onehelp.backend.common.web.PageResponse;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ActionServiceImpl implements ActionService {

    private static final int MAX_PAGE_SIZE = 100;

    private final PublicActionRepository publicActionRepository;
    private final ActionMapper actionMapper;

    public ActionServiceImpl(PublicActionRepository publicActionRepository, ActionMapper actionMapper) {
        this.publicActionRepository = publicActionRepository;
        this.actionMapper = actionMapper;
    }

    @Override
    public PageResponse<ActionSummaryResponse> list(
            ActionCategory category, String search, Instant dateFrom, Instant dateTo, Pageable pageable) {
        Pageable clamped = pageable.getPageSize() > MAX_PAGE_SIZE
                ? PageRequest.of(pageable.getPageNumber(), MAX_PAGE_SIZE, pageable.getSort())
                : pageable;
        String normalizedSearch = (search == null || search.isBlank()) ? null : search.trim();
        var page = publicActionRepository
                .search(category, normalizedSearch, dateFrom, dateTo, clamped)
                .map(actionMapper::toSummary);
        return PageResponse.of(page);
    }

    @Override
    public ActionDetailsResponse getById(UUID actionId) {
        var view = publicActionRepository.findById(actionId).orElseThrow(ActionNotFoundException::new);
        return actionMapper.toDetails(view);
    }
}
