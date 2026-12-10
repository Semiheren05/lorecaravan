package com.semiheren.lorecaravan.catalog.internal.service;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.semiheren.lorecaravan.account.AccountApi;
import com.semiheren.lorecaravan.catalog.internal.dto.AdminGameRequestResponse;
import com.semiheren.lorecaravan.catalog.internal.dto.GameForm;
import com.semiheren.lorecaravan.catalog.internal.dto.RejectForm;
import com.semiheren.lorecaravan.catalog.internal.entity.GameRequest;
import com.semiheren.lorecaravan.catalog.internal.entity.RequestStatus;
import com.semiheren.lorecaravan.catalog.internal.exception.CatalogException;
import com.semiheren.lorecaravan.catalog.internal.exception.CatalogException.Reason;
import com.semiheren.lorecaravan.catalog.internal.repository.GameRequestRepository;
import com.semiheren.lorecaravan.catalog.internal.validation.LinkParser;
import com.semiheren.lorecaravan.shared.error.NotFoundException;

/** Admin review of game requests. Callers must be authorized (ROLE_ADMIN). Approval happens in game creation. */
@Service
public class AdminGameRequestService {

    private static final int MAX_LISTED = 200;

    private static final Logger log = LoggerFactory.getLogger(AdminGameRequestService.class);

    private final GameRequestRepository requestRepository;
    private final AccountApi accountApi;

    public AdminGameRequestService(GameRequestRepository requestRepository, AccountApi accountApi) {
        this.requestRepository = requestRepository;
        this.accountApi = accountApi;
    }

    @Transactional(readOnly = true)
    public List<AdminGameRequestResponse> pending() {
        List<GameRequest> requests = requestRepository.findByStatusOrderByCreatedAtAsc(RequestStatus.PENDING,
                PageRequest.of(0, MAX_LISTED));
        Set<Long> userIds = new HashSet<>();
        requests.forEach(request -> {
            if (request.getRequesterId() != null) {
                userIds.add(request.getRequesterId());
            }
        });
        Map<Long, String> names = accountApi.usernamesByIds(userIds);
        return requests.stream().map(request -> toResponse(request, names)).toList();
    }

    /** The pending request used to prefill the new-game form. */
    @Transactional(readOnly = true)
    public AdminGameRequestResponse getPending(long requestId) {
        GameRequest request = requireRequest(requestId);
        if (request.getStatus() != RequestStatus.PENDING) {
            throw new CatalogException(Reason.REQUEST_NOT_PENDING);
        }
        Map<Long, String> names = request.getRequesterId() == null ? Map.of()
                : accountApi.usernamesByIds(Set.of(request.getRequesterId()));
        return toResponse(request, names);
    }

    public GameForm prefill(AdminGameRequestResponse request) {
        return new GameForm(request.name(), "", "", "", "", "", null, false, List.of(), List.of(), "");
    }

    @Transactional
    public void reject(long requestId, RejectForm form, long adminId) {
        GameRequest request = requireRequest(requestId);
        if (request.getStatus() != RequestStatus.PENDING) {
            throw new CatalogException(Reason.REQUEST_NOT_PENDING);
        }
        String note = form.reviewNote() == null || form.reviewNote().isBlank() ? null : form.reviewNote().strip();
        if (requestRepository.rejectIfPending(requestId, adminId, note, Instant.now()) == 0) {
            log.warn("Game request already handled: requestId={}", requestId);
            throw new CatalogException(Reason.REQUEST_NOT_PENDING);
        }
        log.info("Game request rejected: requestId={} adminId={}", requestId, adminId);
    }

    private GameRequest requireRequest(long requestId) {
        return requestRepository.findById(requestId).orElseThrow(() -> new NotFoundException("Request not found"));
    }

    private AdminGameRequestResponse toResponse(GameRequest request, Map<Long, String> names) {
        List<String> links = LinkParser.parseOrNull(request.getLinks());
        return new AdminGameRequestResponse(request.getId(), request.getName(), links == null ? List.of() : links,
                request.getNote(), request.getRequesterId() == null ? null : names.get(request.getRequesterId()),
                request.getCreatedAt());
    }
}
