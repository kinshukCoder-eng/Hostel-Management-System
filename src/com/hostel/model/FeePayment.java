package com.hostel.model;

import java.time.LocalDate;

public record FeePayment(
        int paymentId,
        int studentId,
        String studentName,
        String billingMonth,
        double amountPaid,
        LocalDate paymentDate,
        String paymentMode,
        String remarks) {

    public FeePayment(
            int studentId, String billingMonth, double amountPaid, LocalDate paymentDate, String paymentMode, String remarks) {
        this(0, studentId, null, billingMonth, amountPaid, paymentDate, paymentMode, remarks);
    }
}
