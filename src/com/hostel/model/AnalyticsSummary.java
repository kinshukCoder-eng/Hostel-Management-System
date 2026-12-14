package com.hostel.model;

import java.util.DoubleSummaryStatistics;
import java.util.List;
import java.util.Map;

public record AnalyticsSummary(
        List<RoomTypeStats> roomTypeStats,
        DoubleSummaryStatistics rentStats,
        double totalExpectedRent,
        double totalCollectedThisMonth,
        double totalPendingDues,
        long fullyPaidStudents,
        long unpaidOrPartialStudents,
        Map<String, Long> complaintsByStatus,
        Map<String, Long> complaintsByCategory) {

    public record RoomTypeStats(
            String roomType,
            long roomCount,
            int occupiedBeds,
            int totalCapacity,
            double occupancyPercent) {
    }
}
