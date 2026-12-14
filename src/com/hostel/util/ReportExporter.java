package com.hostel.util;

import com.hostel.model.AllotmentView;
import com.hostel.model.ComplaintView;
import com.hostel.model.PendingDueView;
import com.hostel.model.Room;
import com.hostel.service.HostelService;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

public class ReportExporter {
    private static final Path REPORTS_DIR = Path.of("reports");

    public record ExportResult(
            String reportName,
            String filePath,
            int rowCount) {
    }

    public static List<ExportResult> exportMonthlyReports(HostelService service) throws Exception {
        Files.createDirectories(REPORTS_DIR);
        String monthTag = YearMonth.now().toString();

        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            List<Callable<ExportResult>> tasks = List.of(
                    () -> exportRooms(service, monthTag),
                    () -> exportAllotments(service, monthTag),
                    () -> exportPendingDues(service, monthTag),
                    () -> exportComplaints(service, monthTag)
            );

            List<Future<ExportResult>> futures = new ArrayList<>(tasks.size());
            for (Callable<ExportResult> task : tasks) {
                futures.add(pool.submit(task));
            }

            List<ExportResult> results = new ArrayList<>(futures.size());
            for (Future<ExportResult> future : futures) {
                try {
                    results.add(future.get());
                } catch (ExecutionException e) {
                    Throwable cause = e.getCause();
                    if (cause instanceof Exception ex) {
                        throw ex;
                    }
                    throw new RuntimeException(cause);
                }
            }
            return results;
        } finally {
            pool.shutdown();
            if (!pool.awaitTermination(10, TimeUnit.SECONDS)) {
                pool.shutdownNow();
            }
        }
    }

    private static ExportResult exportRooms(HostelService service, String monthTag) throws Exception {
        List<Room> rooms = service.getAllRooms();
        Path file = REPORTS_DIR.resolve("rooms_" + monthTag + ".csv");
        try (BufferedWriter writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            writeCsvRow(writer, "Room ID", "Room Number", "Room Type", "Capacity", "Occupied Beds", "Monthly Rent", "Occupants");
            for (Room r : rooms) {
                writeCsvRow(writer,
                        String.valueOf(r.getRoomId()),
                        r.getRoomNumber(),
                        r.getRoomType(),
                        String.valueOf(r.getCapacity()),
                        String.valueOf(r.getOccupiedBeds()),
                        String.format("%.2f", r.getMonthlyRent()),
                        r.getOccupants());
            }
        }
        return new ExportResult("Rooms Summary", file.toString(), rooms.size());
    }

    private static ExportResult exportAllotments(HostelService service, String monthTag) throws Exception {
        List<AllotmentView> allotments = service.getActiveAllotments();
        Path file = REPORTS_DIR.resolve("allotments_" + monthTag + ".csv");
        try (BufferedWriter writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            writeCsvRow(writer, "Allotment ID", "Student ID", "Student Name", "Room Number", "Room Type", "Allotted Date");
            for (AllotmentView a : allotments) {
                writeCsvRow(writer,
                        String.valueOf(a.allotmentId()),
                        String.valueOf(a.studentId()),
                        a.studentName(),
                        a.roomNumber(),
                        a.roomType(),
                        a.allottedDate() != null ? a.allottedDate().toString() : "");
            }
        }
        return new ExportResult("Active Allotments", file.toString(), allotments.size());
    }

    private static ExportResult exportPendingDues(HostelService service, String monthTag) throws Exception {
        List<PendingDueView> dues = service.getPendingDuesSorted();
        Path file = REPORTS_DIR.resolve("pending_dues_" + monthTag + ".csv");
        try (BufferedWriter writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            writeCsvRow(writer, "Student ID", "Full Name", "Phone", "Room Number", "Billing Month",
                    "Monthly Rent", "Total Paid", "Pending Amount", "Payment Status");
            for (PendingDueView d : dues) {
                writeCsvRow(writer,
                        String.valueOf(d.studentId()),
                        d.fullName(),
                        d.phone(),
                        d.roomNumber(),
                        d.billingMonth(),
                        String.format("%.2f", d.monthlyRent()),
                        String.format("%.2f", d.totalPaid()),
                        String.format("%.2f", d.pendingAmount()),
                        d.paymentStatus());
            }
        }
        return new ExportResult("Pending Dues", file.toString(), dues.size());
    }

    private static ExportResult exportComplaints(HostelService service, String monthTag) throws Exception {
        List<ComplaintView> complaints = service.getAllComplaints();
        Path file = REPORTS_DIR.resolve("complaints_" + monthTag + ".csv");
        try (BufferedWriter writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            writeCsvRow(writer, "Complaint ID", "Student ID", "Student Name", "Room Number",
                    "Category", "Priority", "Status", "Description", "Created At", "Resolved At");
            for (ComplaintView c : complaints) {
                writeCsvRow(writer,
                        String.valueOf(c.complaintId()),
                        String.valueOf(c.studentId()),
                        c.studentName(),
                        c.roomNumber(),
                        c.category(),
                        c.priority(),
                        c.status(),
                        c.description(),
                        c.createdAt() != null ? c.createdAt().toString() : "",
                        c.resolvedAt() != null ? c.resolvedAt().toString() : "");
            }
        }
        return new ExportResult("Complaints Log", file.toString(), complaints.size());
    }

    private static void writeCsvRow(BufferedWriter writer, String... fields) throws IOException {
        for (int i = 0; i < fields.length; i++) {
            if (i > 0) {
                writer.write(',');
            }
            writer.write(escapeCsv(fields[i]));
        }
        writer.newLine();
    }

    public static String escapeCsv(String value) {
        if (value == null) {
            return "";
        }
        boolean needsQuoting = value.indexOf(',') >= 0
                || value.indexOf('"') >= 0
                || value.indexOf('\n') >= 0
                || value.indexOf('\r') >= 0;
        if (!needsQuoting) {
            return value;
        }
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }
}
