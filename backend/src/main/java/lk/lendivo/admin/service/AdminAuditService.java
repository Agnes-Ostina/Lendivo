package lk.lendivo.admin.service;

import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import lk.lendivo.admin.domain.AdminActionType;
import lk.lendivo.admin.domain.AdminAuditLog;
import lk.lendivo.admin.domain.AdminTargetEntityType;
import lk.lendivo.admin.exception.AdminValidationException;
import lk.lendivo.admin.repository.AdminAuditLogRepository;
import lk.lendivo.admin.web.dto.AdminAuditLogResponse;
import lk.lendivo.admin.web.dto.AdminPageResponse;
import lk.lendivo.identity.domain.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminAuditService {

    private static final int DEFAULT_PAGE = 0;
    private static final int DEFAULT_SIZE = 15;
    private static final int MAX_SIZE = 50;

    private final AdminAuditLogRepository auditLogRepository;

    public AdminAuditService(AdminAuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    /**
     * Participates in the caller's active transaction so every administrative state mutation
     * and its audit log record commit or roll back atomically.
     */
    @Transactional
    public AdminAuditLog recordAction(
            User adminActor,
            AdminActionType actionType,
            AdminTargetEntityType targetEntityType,
            UUID targetEntityId,
            String previousStatus,
            String newStatus,
            String reason,
            String summary
    ) {
        AdminAuditLog entry = new AdminAuditLog(
                adminActor,
                actionType,
                targetEntityType,
                targetEntityId,
                previousStatus,
                newStatus,
                normalizeOptional(reason, 1000),
                truncate(summary, 500)
        );
        return auditLogRepository.saveAndFlush(entry);
    }

    @Transactional(readOnly = true)
    public List<AdminAuditLogResponse> getRecentAuditLogs() {
        return auditLogRepository.findTop8ByOrderByCreatedAtDesc()
                .stream()
                .map(AdminAuditLogResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public AdminPageResponse<AdminAuditLogResponse> searchAuditLogs(
            UUID adminUserId,
            String rawActionType,
            String rawTargetEntityType,
            LocalDate fromDate,
            LocalDate toDate,
            Integer rawPage,
            Integer rawSize
    ) {
        AdminActionType actionType = parseOptionalActionType(rawActionType);
        AdminTargetEntityType targetEntityType = parseOptionalTargetEntityType(rawTargetEntityType);
        validateDateRange(fromDate, toDate);
        PageRequest pageable = buildPageable(rawPage, rawSize);

        Specification<AdminAuditLog> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (adminUserId != null) {
                predicates.add(cb.equal(root.get("adminUser").get("id"), adminUserId));
            }
            if (actionType != null) {
                predicates.add(cb.equal(root.get("actionType"), actionType));
            }
            if (targetEntityType != null) {
                predicates.add(cb.equal(root.get("targetEntityType"), targetEntityType));
            }
            if (fromDate != null) {
                Instant start = fromDate.atStartOfDay(ZoneOffset.UTC).toInstant();
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), start));
            }
            if (toDate != null) {
                Instant endExclusive = toDate.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
                predicates.add(cb.lessThan(root.get("createdAt"), endExclusive));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<AdminAuditLogResponse> page = auditLogRepository.findAll(spec, pageable)
                .map(AdminAuditLogResponse::from);
        return AdminPageResponse.from(page);
    }

    private static PageRequest buildPageable(Integer rawPage, Integer rawSize) {
        int page = rawPage == null ? DEFAULT_PAGE : rawPage;
        int size = rawSize == null ? DEFAULT_SIZE : rawSize;
        if (page < 0) {
            throw new AdminValidationException(
                    "Invalid page number.",
                    Map.of("page", "Page number must be 0 or greater.")
            );
        }
        if (size < 1 || size > MAX_SIZE) {
            throw new AdminValidationException(
                    "Invalid page size.",
                    Map.of("size", "Page size must be between 1 and " + MAX_SIZE + ".")
            );
        }
        return PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
    }

    private static void validateDateRange(LocalDate from, LocalDate to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new AdminValidationException(
                    "Invalid date range.",
                    Map.of("fromDate", "Start date must be on or before end date.")
            );
        }
    }

    private static AdminActionType parseOptionalActionType(String raw) {
        if (raw == null || raw.isBlank() || raw.equalsIgnoreCase("ALL")) {
            return null;
        }
        try {
            return AdminActionType.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new AdminValidationException(
                    "Invalid actionType filter.",
                    Map.of("actionType", "Unsupported admin action type.")
            );
        }
    }

    private static AdminTargetEntityType parseOptionalTargetEntityType(String raw) {
        if (raw == null || raw.isBlank() || raw.equalsIgnoreCase("ALL")) {
            return null;
        }
        try {
            return AdminTargetEntityType.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new AdminValidationException(
                    "Invalid targetEntityType filter.",
                    Map.of("targetEntityType", "Unsupported target entity type.")
            );
        }
    }

    private static String normalizeOptional(String value, int maxLen) {
        if (value == null) return null;
        String trimmed = value.trim();
        if (trimmed.isEmpty()) return null;
        return trimmed.length() > maxLen ? trimmed.substring(0, maxLen) : trimmed;
    }

    private static String truncate(String value, int maxLen) {
        if (value == null || value.isBlank()) return "Administrative action recorded.";
        String trimmed = value.trim();
        return trimmed.length() > maxLen ? trimmed.substring(0, maxLen) : trimmed;
    }
}
