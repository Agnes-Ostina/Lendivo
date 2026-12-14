package lk.lendivo.admin.web.dto;

import java.util.List;
import java.util.Map;

public record AdminDashboardSummaryResponse(
        long totalUsers,
        long activeUsers,
        long disabledUsers,
        Map<String, Long> usersByRole,
        long totalProviders,
        long pendingProviders,
        long approvedProviders,
        long rejectedProviders,
        long notRequiredProviders,
        long totalListings,
        long publishedListings,
        long draftListings,
        long unpublishedListings,
        long deactivatedListings,
        long totalReservations,
        Map<String, Long> reservationsByStatus,
        long totalPaymentTransactions,
        Map<String, Long> paymentsByStatus,
        List<AdminAuditLogResponse> recentAuditLogs
) {
}
