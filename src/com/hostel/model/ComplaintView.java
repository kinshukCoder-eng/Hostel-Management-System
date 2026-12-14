package com.hostel.model;

import java.time.LocalDateTime;

public record ComplaintView(
        int complaintId,
        int studentId,
        String studentName,
        Integer roomId,
        String roomNumber,
        String category,
        String priority,
        String description,
        String status,
        LocalDateTime createdAt,
        LocalDateTime resolvedAt) {
}
