package com.hostel.model;

public record PendingDueView(
        int studentId,
        String fullName,
        String phone,
        int roomId,
        String roomNumber,
        String billingMonth,
        double monthlyRent,
        double totalPaid,
        double pendingAmount,
        String paymentStatus) {
}
