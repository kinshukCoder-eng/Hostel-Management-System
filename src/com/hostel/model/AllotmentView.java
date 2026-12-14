package com.hostel.model;

import java.time.LocalDate;

public record AllotmentView(
        int allotmentId,
        int studentId,
        String studentName,
        String roomNumber,
        String roomType,
        LocalDate allottedDate) {
}
