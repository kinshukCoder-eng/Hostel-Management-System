package com.hostel.model;

import java.time.LocalDate;

public record AllotmentView(
        int allotmentId,
        int studentId,
        String studentName,
        String roomNumber,
        String roomType,
        LocalDate allottedDate) {

    @Override
    public String toString() {
        return String.format("Allotment #%d | Student: %s (ID: %d) | Room: %s (%s) | Date: %s",
                allotmentId, studentName, studentId, roomNumber, roomType, allottedDate);
    }
}
