package com.hostel.service;

import com.hostel.dao.AllotmentDAO;
import com.hostel.dao.ComplaintDAO;
import com.hostel.dao.FeeDAO;
import com.hostel.dao.RoomDAO;
import com.hostel.dao.StudentDAO;
import com.hostel.exception.RoomFullException;
import com.hostel.exception.StudentAlreadyAllottedException;
import com.hostel.exception.StudentNotFoundException;
import com.hostel.model.AllotmentView;
import com.hostel.model.AnalyticsSummary;
import com.hostel.model.AnalyticsSummary.RoomTypeStats;
import com.hostel.model.ComplaintView;
import com.hostel.model.FeePayment;
import com.hostel.model.PendingDueView;
import com.hostel.model.Room;
import com.hostel.model.Student;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.DoubleSummaryStatistics;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public class HostelService {
    private static final int MYSQL_DUPLICATE_ENTRY_CODE = 1062;
    private static final int MYSQL_FOREIGN_KEY_CODE = 1451;

    private static final Pattern BILLING_MONTH_PATTERN = Pattern.compile("^\\d{4}-(0[1-9]|1[0-2])$");
    private static final Set<String> PAYMENT_MODES = Set.of("CASH", "UPI", "CARD", "BANK_TRANSFER");
    private static final Set<String> COMPLAINT_CATEGORIES =
            Set.of("ELECTRICAL", "PLUMBING", "FURNITURE", "CLEANING", "INTERNET", "OTHER");
    private static final Set<String> COMPLAINT_PRIORITIES = Set.of("HIGH", "MEDIUM", "LOW");
    private static final Set<String> COMPLAINT_STATUSES = Set.of("OPEN", "IN_PROGRESS", "RESOLVED");
    private static final Set<String> STUDENT_STATUSES = Set.of("ACTIVE", "LEFT");

    private final RoomDAO roomDAO = new RoomDAO();
    private final StudentDAO studentDAO = new StudentDAO();
    private final AllotmentDAO allotmentDAO = new AllotmentDAO();
    private final FeeDAO feeDAO = new FeeDAO();
    private final ComplaintDAO complaintDAO = new ComplaintDAO();

    // --- Room Management ---

    public static int deriveCapacity(String roomType) {
        if (roomType == null) {
            throw new IllegalArgumentException("Room type is required.");
        }
        return switch (roomType.trim().toUpperCase()) {
            case "SINGLE" -> 1;
            case "DOUBLE" -> 2;
            case "TRIPLE" -> 3;
            default -> throw new IllegalArgumentException("Room Type must be SINGLE, DOUBLE, or TRIPLE.");
        };
    }

    public void addRoom(Room room) throws SQLException {
        try {
            roomDAO.add(room);
        } catch (SQLException e) {
            if (e.getErrorCode() == MYSQL_DUPLICATE_ENTRY_CODE) {
                throw new IllegalArgumentException("Room number already exists.");
            }
            throw e;
        }
    }

    public List<Room> getAllRooms() throws SQLException {
        return roomDAO.getAll();
    }

    public List<Room> getAvailableRooms() throws SQLException {
        return roomDAO.getAvailableRooms();
    }

    public Room updateRoom(int roomId, String newRoomNumber, String newType, Double newRent) throws SQLException {
        Room existing = roomDAO.getById(roomId);
        if (existing == null) {
            throw new IllegalArgumentException("Room with ID " + roomId + " does not exist.");
        }
        String finalRoomNumber = (newRoomNumber == null || newRoomNumber.isBlank())
                ? existing.getRoomNumber()
                : newRoomNumber.trim().toUpperCase();
        String finalType = (newType == null || newType.isBlank())
                ? existing.getRoomType()
                : newType.trim().toUpperCase();
        int newCapacity = deriveCapacity(finalType);
        if (newCapacity < existing.getOccupiedBeds()) {
            throw new IllegalArgumentException(
                    "Cannot change room " + existing.getRoomNumber() + " to " + finalType
                            + " (capacity " + newCapacity + "): currently has " + existing.getOccupiedBeds() + " occupied bed(s).");
        }
        double finalRent = newRent == null ? existing.getMonthlyRent() : newRent;
        if (!Double.isFinite(finalRent) || finalRent <= 0) {
            throw new IllegalArgumentException("Monthly rent must be greater than 0.");
        }

        Room updated = new Room(
                existing.getRoomId(),
                finalRoomNumber,
                finalType,
                newCapacity,
                existing.getOccupiedBeds(),
                finalRent
        );
        try {
            roomDAO.update(updated);
        } catch (SQLException e) {
            if (e.getErrorCode() == MYSQL_DUPLICATE_ENTRY_CODE) {
                throw new IllegalArgumentException("Room number " + finalRoomNumber + " already exists.");
            }
            throw e;
        }
        return updated;
    }

    public void deleteRoom(int roomId) throws SQLException {
        Room existing = roomDAO.getById(roomId);
        if (existing == null) {
            throw new IllegalArgumentException("Room with ID " + roomId + " does not exist.");
        }
        if (existing.getOccupiedBeds() > 0) {
            throw new IllegalArgumentException(
                    "Cannot delete room " + existing.getRoomNumber() + ": it currently has "
                            + existing.getOccupiedBeds() + " occupied bed(s). Vacate students first.");
        }
        try {
            roomDAO.delete(roomId);
        } catch (SQLException e) {
            if (e.getErrorCode() == MYSQL_FOREIGN_KEY_CODE) {
                throw new IllegalArgumentException(
                        "Cannot delete room " + existing.getRoomNumber()
                                + ": it has existing allotment or complaint history.");
            }
            throw e;
        }
    }

    // --- Student Management ---

    public void registerStudent(Student student) throws SQLException {
        try {
            studentDAO.add(student);
        } catch (SQLException e) {
            if (e.getErrorCode() == MYSQL_DUPLICATE_ENTRY_CODE) {
                throw new IllegalArgumentException("A student with this phone number is already registered.");
            }
            throw e;
        }
    }

    public List<Student> getAllStudents() throws SQLException {
        return studentDAO.getAll();
    }

    public List<Student> getActiveStudents() throws SQLException {
        return studentDAO.getAll().stream()
                .filter(s -> "ACTIVE".equalsIgnoreCase(s.getStatus()))
                .toList();
    }

    public List<Student> getUnallottedActiveStudents() throws SQLException {
        List<Student> allStudents = studentDAO.getAll();
        Map<Integer, String> activeAllotments = allotmentDAO.getActiveStudentRooms();
        List<Student> unallotted = new ArrayList<>();
        for (Student student : allStudents) {
            if ("ACTIVE".equalsIgnoreCase(student.getStatus())
                    && !activeAllotments.containsKey(student.getStudentId())) {
                unallotted.add(student);
            }
        }
        return unallotted;
    }

    public void updateStudent(
            int studentId, String fullName, String phone, String email, String guardianPhone, String status)
            throws SQLException, StudentNotFoundException {
        Student existing = studentDAO.getById(studentId);
        if (existing == null) {
            throw new StudentNotFoundException("Student with ID " + studentId + " not found.");
        }
        String normalizedStatus = status.trim().toUpperCase();
        if (!STUDENT_STATUSES.contains(normalizedStatus)) {
            throw new IllegalArgumentException("Status must be ACTIVE or LEFT.");
        }
        if ("LEFT".equals(normalizedStatus) && allotmentDAO.hasActiveAllotment(studentId)) {
            throw new IllegalArgumentException(
                    "Cannot mark student as LEFT while they still occupy a room. Use Vacate Room instead.");
        }
        Student updated = new Student(
                studentId, fullName, phone, email, guardianPhone, existing.getJoinDate(), normalizedStatus);
        try {
            studentDAO.update(updated);
        } catch (SQLException e) {
            if (e.getErrorCode() == MYSQL_DUPLICATE_ENTRY_CODE) {
                throw new IllegalArgumentException("Another student with this phone number already exists.");
            }
            throw e;
        }
    }

    public void deleteStudent(int studentId) throws SQLException, StudentNotFoundException {
        Student existing = studentDAO.getById(studentId);
        if (existing == null) {
            throw new StudentNotFoundException("Student with ID " + studentId + " not found.");
        }
        if (allotmentDAO.hasActiveAllotment(studentId)) {
            throw new IllegalArgumentException(
                    "Cannot delete student " + existing.getFullName()
                            + ": student currently has an active room allotment. Vacate first.");
        }
        try {
            studentDAO.delete(studentId);
        } catch (SQLException e) {
            if (e.getErrorCode() == MYSQL_FOREIGN_KEY_CODE) {
                throw new IllegalArgumentException(
                        "Cannot delete student " + existing.getFullName()
                                + ": student has existing allotment, fee, or complaint history.");
            }
            throw e;
        }
    }

    // --- Allotments & Transfers ---

    public List<AllotmentView> getActiveAllotments() throws SQLException {
        return allotmentDAO.getActiveAllotments();
    }

    public int getActiveAllotmentCount() throws SQLException {
        return allotmentDAO.getActiveAllotmentCount();
    }

    public Map<Integer, String> getStudentRoomAllotments() throws SQLException {
        return allotmentDAO.getActiveStudentRooms();
    }

    public void assignRoomToStudent(int studentId, int roomId)
            throws SQLException, StudentNotFoundException, RoomFullException, StudentAlreadyAllottedException {
        Student student = studentDAO.getById(studentId);
        if (student == null) {
            throw new StudentNotFoundException("Student with ID " + studentId + " not found.");
        }
        if (!"ACTIVE".equalsIgnoreCase(student.getStatus())) {
            throw new IllegalArgumentException("Cannot allot a room to a student with status " + student.getStatus() + ".");
        }
        if (allotmentDAO.hasActiveAllotment(studentId)) {
            throw new StudentAlreadyAllottedException("Student already has an active room allotment.");
        }
        Room room = roomDAO.getById(roomId);
        if (room == null) {
            throw new IllegalArgumentException("Room with ID " + roomId + " does not exist.");
        }
        if (!room.hasVacancy()) {
            throw new RoomFullException("Room " + room.getRoomNumber() + " is already full.");
        }
        allotmentDAO.allotRoom(studentId, roomId);
    }

    public void vacateStudentRoom(int studentId, boolean markStudentLeft)
            throws SQLException, StudentNotFoundException {
        Student student = studentDAO.getById(studentId);
        if (student == null) {
            throw new StudentNotFoundException("Student with ID " + studentId + " not found.");
        }
        if (!allotmentDAO.hasActiveAllotment(studentId)) {
            throw new IllegalArgumentException(
                    "Student " + student.getFullName() + " does not have an active room allotment.");
        }
        allotmentDAO.vacateRoom(studentId, markStudentLeft);
    }

    public void transferStudentRoom(int studentId, int newRoomId)
            throws SQLException, StudentNotFoundException, RoomFullException {
        Student student = studentDAO.getById(studentId);
        if (student == null) {
            throw new StudentNotFoundException("Student with ID " + studentId + " not found.");
        }
        Integer currentRoomId = allotmentDAO.getActiveRoomIdForStudent(studentId);
        if (currentRoomId == null) {
            throw new IllegalArgumentException(
                    "Student " + student.getFullName() + " does not have an active room allotment to transfer.");
        }
        Room targetRoom = roomDAO.getById(newRoomId);
        if (targetRoom == null) {
            throw new IllegalArgumentException("Target room with ID " + newRoomId + " does not exist.");
        }
        if (currentRoomId == newRoomId) {
            throw new IllegalArgumentException(
                    "Student is already allotted to room " + targetRoom.getRoomNumber() + ".");
        }
        if (!targetRoom.hasVacancy()) {
            throw new RoomFullException("Room " + targetRoom.getRoomNumber() + " is already full.");
        }
        allotmentDAO.transferRoom(studentId, newRoomId);
    }

    // --- Fee Tracking ---

    public void recordFeePayment(
            int studentId, String billingMonth, double amountPaid, String paymentMode, String remarks)
            throws SQLException, StudentNotFoundException {
        Student student = studentDAO.getById(studentId);
        if (student == null) {
            throw new StudentNotFoundException("Student with ID " + studentId + " not found.");
        }
        if (billingMonth == null || !BILLING_MONTH_PATTERN.matcher(billingMonth.trim()).matches()) {
            throw new IllegalArgumentException("Billing month must be in YYYY-MM format (e.g., 2026-12).");
        }
        if (!Double.isFinite(amountPaid) || amountPaid <= 0) {
            throw new IllegalArgumentException("Payment amount must be greater than 0.");
        }
        String normalizedMode = paymentMode == null ? "" : paymentMode.trim().toUpperCase();
        if (!PAYMENT_MODES.contains(normalizedMode)) {
            throw new IllegalArgumentException("Payment mode must be CASH, UPI, CARD, or BANK_TRANSFER.");
        }
        String cleanRemarks = (remarks == null || remarks.isBlank() || "-".equals(remarks.trim()))
                ? null
                : remarks.trim();
        if (cleanRemarks != null && cleanRemarks.length() > 36) {
            throw new IllegalArgumentException("Remarks must not exceed 36 characters.");
        }
        for (PendingDueView due : feeDAO.getCurrentMonthPendingDues()) {
            if (due.studentId() == studentId && due.billingMonth().equals(billingMonth.trim())) {
                if (due.pendingAmount() <= 0) {
                    throw new IllegalArgumentException(
                            "Student " + student.getFullName() + " has already paid full rent for " + due.billingMonth() + ".");
                }
                if (amountPaid > due.pendingAmount() + 0.001) {
                    throw new IllegalArgumentException(
                            "Amount ₹" + String.format("%,.2f", amountPaid)
                                    + " exceeds pending due of ₹" + String.format("%,.2f", due.pendingAmount()) + ".");
                }
                break;
            }
        }
        feeDAO.recordPayment(new FeePayment(
                studentId, billingMonth.trim(), amountPaid, LocalDate.now(), normalizedMode, cleanRemarks));
    }

    public void deleteFeePayment(int paymentId) throws SQLException {
        if (!feeDAO.deletePayment(paymentId)) {
            throw new IllegalArgumentException("Fee payment with ID " + paymentId + " not found.");
        }
    }

    public List<PendingDueView> getPendingDuesSorted() throws SQLException {
        List<PendingDueView> dues = new ArrayList<>(feeDAO.getCurrentMonthPendingDues());
        dues.sort(pendingDuesComparator());
        return dues;
    }

    public static Comparator<PendingDueView> pendingDuesComparator() {
        return Comparator.comparingDouble(PendingDueView::pendingAmount).reversed()
                .thenComparing(PendingDueView::fullName, String.CASE_INSENSITIVE_ORDER);
    }

    public List<FeePayment> getPaymentHistory(Integer studentIdFilter) throws SQLException {
        return feeDAO.getPaymentHistory(studentIdFilter);
    }

    // --- Complaint Desk ---

    public void logComplaint(int studentId, String category, String priority, String description)
            throws SQLException, StudentNotFoundException {
        Student student = studentDAO.getById(studentId);
        if (student == null) {
            throw new StudentNotFoundException("Student with ID " + studentId + " not found.");
        }
        String normalizedCategory = category == null ? "" : category.trim().toUpperCase();
        if (!COMPLAINT_CATEGORIES.contains(normalizedCategory)) {
            throw new IllegalArgumentException(
                    "Category must be ELECTRICAL, PLUMBING, FURNITURE, CLEANING, INTERNET, or OTHER.");
        }
        String normalizedPriority = priority == null ? "" : priority.trim().toUpperCase();
        if (!COMPLAINT_PRIORITIES.contains(normalizedPriority)) {
            throw new IllegalArgumentException("Priority must be HIGH, MEDIUM, or LOW.");
        }
        String cleanDesc = description == null ? "" : description.trim();
        if (cleanDesc.length() < 5 || cleanDesc.length() > 36) {
            throw new IllegalArgumentException("Description must be between 5 and 36 characters.");
        }

        Integer activeRoomId = allotmentDAO.getActiveRoomIdForStudent(studentId);
        complaintDAO.addComplaint(studentId, activeRoomId, normalizedCategory, normalizedPriority, cleanDesc);
    }

    public List<ComplaintView> getPrioritizedOpenComplaints() throws SQLException {
        return prioritizeComplaints(complaintDAO.getOpenComplaints());
    }

    public static List<ComplaintView> prioritizeComplaints(List<ComplaintView> complaints) {
        PriorityQueue<ComplaintView> queue = new PriorityQueue<>(
                Comparator.comparingInt((ComplaintView c) -> priorityRank(c.priority()))
                        .thenComparing(ComplaintView::createdAt, Comparator.nullsLast(LocalDateTime::compareTo))
                        .thenComparingInt(ComplaintView::complaintId)
        );
        queue.addAll(complaints);
        List<ComplaintView> ordered = new ArrayList<>(queue.size());
        while (!queue.isEmpty()) {
            ordered.add(queue.poll());
        }
        return ordered;
    }

    private static int priorityRank(String priority) {
        if (priority == null) {
            return 3;
        }
        return switch (priority.toUpperCase()) {
            case "HIGH" -> 0;
            case "MEDIUM" -> 1;
            case "LOW" -> 2;
            default -> 3;
        };
    }

    public List<ComplaintView> getAllComplaints() throws SQLException {
        return complaintDAO.getAllComplaints();
    }

    public int getOpenComplaintCount() throws SQLException {
        return complaintDAO.getOpenComplaints().size();
    }

    public void updateComplaintStatus(int complaintId, String newStatus) throws SQLException {
        String normalizedStatus = newStatus == null ? "" : newStatus.trim().toUpperCase();
        if (!COMPLAINT_STATUSES.contains(normalizedStatus)) {
            throw new IllegalArgumentException("Status must be OPEN, IN_PROGRESS, or RESOLVED.");
        }
        boolean updated = complaintDAO.updateComplaintStatus(complaintId, normalizedStatus);
        if (!updated) {
            throw new IllegalArgumentException("Complaint with ID " + complaintId + " not found.");
        }
    }

    public void deleteComplaint(int complaintId) throws SQLException {
        if (!complaintDAO.deleteComplaint(complaintId)) {
            throw new IllegalArgumentException("Complaint with ID " + complaintId + " not found.");
        }
    }

    // --- Stream API Analytics & Database Metadata ---

    public AnalyticsSummary getAnalyticsSummary() throws SQLException {
        List<Room> rooms = roomDAO.getAll();
        List<PendingDueView> dues = feeDAO.getCurrentMonthPendingDues();
        List<ComplaintView> complaints = complaintDAO.getAllComplaints();

        Map<String, List<Room>> roomsByType = rooms.stream()
                .collect(Collectors.groupingBy(Room::getRoomType));

        List<RoomTypeStats> roomTypeStats = List.of("SINGLE", "DOUBLE", "TRIPLE").stream()
                .filter(roomsByType::containsKey)
                .map(type -> {
                    List<Room> group = roomsByType.get(type);
                    int occupied = group.stream().mapToInt(Room::getOccupiedBeds).sum();
                    int capacity = group.stream().mapToInt(Room::getCapacity).sum();
                    double pct = capacity == 0 ? 0.0 : (occupied * 100.0) / capacity;
                    return new RoomTypeStats(type, group.size(), occupied, capacity, pct);
                })
                .toList();

        DoubleSummaryStatistics rentStats = rooms.stream()
                .collect(Collectors.summarizingDouble(Room::getMonthlyRent));

        double totalExpectedRent = dues.stream().mapToDouble(PendingDueView::monthlyRent).sum();
        double totalCollected = dues.stream().mapToDouble(PendingDueView::totalPaid).sum();
        double totalPending = dues.stream().mapToDouble(PendingDueView::pendingAmount).sum();

        Map<Boolean, List<PendingDueView>> paymentPartition = dues.stream()
                .collect(Collectors.partitioningBy(d -> "PAID".equalsIgnoreCase(d.paymentStatus())));
        long fullyPaid = paymentPartition.get(true).size();
        long unpaidOrPartial = paymentPartition.get(false).size();

        Map<String, Long> complaintsByStatus = complaints.stream()
                .collect(Collectors.groupingBy(ComplaintView::status, Collectors.counting()));
        Map<String, Long> complaintsByCategory = complaints.stream()
                .collect(Collectors.groupingBy(ComplaintView::category, Collectors.counting()))
                .entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed()
                        .thenComparing(Map.Entry.comparingByKey()))
                .collect(Collectors.toMap(
                        Map.Entry::getKey, Map.Entry::getValue, (a, b) -> a, LinkedHashMap::new));

        return new AnalyticsSummary(
                roomTypeStats,
                rentStats,
                totalExpectedRent,
                totalCollected,
                totalPending,
                fullyPaid,
                unpaidOrPartial,
                complaintsByStatus,
                complaintsByCategory
        );
    }
}
