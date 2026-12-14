package com.hostel.model;

import java.time.LocalDate;

public class Student extends Person {
    private int studentId;
    private String guardianPhone;
    private LocalDate joinDate;
    private String status;

    public Student(String fullName, String phone, String email, String guardianPhone, LocalDate joinDate) {
        super(fullName, phone, email);
        this.guardianPhone = guardianPhone;
        this.joinDate = joinDate;
        this.status = "ACTIVE";
    }

    public Student(int studentId, String fullName, String phone, String email, String guardianPhone, LocalDate joinDate, String status) {
        super(fullName, phone, email);
        this.studentId = studentId;
        this.guardianPhone = guardianPhone;
        this.joinDate = joinDate;
        this.status = status;
    }

    public int getStudentId() { return studentId; }
    public String getGuardianPhone() { return guardianPhone; }
    public LocalDate getJoinDate() { return joinDate; }
    public String getStatus() { return status; }

    @Override
    public String toString() {
        return String.format("ID: %d | Name: %s | Phone: %s | Status: %s", studentId, fullName, phone, status);
    }
}
