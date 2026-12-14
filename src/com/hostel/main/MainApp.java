package com.hostel.main;

import com.hostel.exception.RoomFullException;
import com.hostel.exception.StudentAlreadyAllottedException;
import com.hostel.exception.StudentNotFoundException;
import com.hostel.model.AllotmentView;
import com.hostel.model.ComplaintView;
import com.hostel.model.FeePayment;
import com.hostel.model.PendingDueView;
import com.hostel.model.Room;
import com.hostel.model.Student;
import com.hostel.service.HostelService;
import com.hostel.util.ConsoleUI;
import com.hostel.util.ConsoleUI.FormField;
import com.hostel.util.ReportExporter;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

public class MainApp {
    private static final HostelService service = new HostelService();

    private static final String[] MAIN_MENU = {
            "1. Room Management",
            "2. Student Management",
            "3. Allotments & Transfers",
            "4. Fee Tracking",
            "5. Complaint Desk",
            "6. Analytics & Reports",
            "0. Exit"
    };

    private static final String[] ROOM_MENU = {
            "1. Add New Room",
            "2. View All Rooms",
            "3. View Available Rooms",
            "4. Update Room",
            "5. Delete Room",
            "0. Back to Main Menu"
    };

    private static final String[] STUDENT_MENU = {
            "1. Register Student",
            "2. View All Students",
            "3. Update Student",
            "4. Delete Student",
            "0. Back to Main Menu"
    };

    private static final String[] ALLOTMENT_MENU = {
            "1. Allot Room to Student",
            "2. View Current Allotments",
            "3. Transfer Room",
            "4. Vacate Room / Check-Out",
            "0. Back to Main Menu"
    };

    private static final String[] FEE_MENU = {
            "1. Record Fee Payment",
            "2. View Current Month Pending Dues",
            "3. View Payment History",
            "4. Delete Fee Payment",
            "0. Back to Main Menu"
    };

    private static final String[] COMPLAINT_MENU = {
            "1. Log New Complaint",
            "2. View Open Complaints",
            "3. Update Complaint Status",
            "4. View All Complaints",
            "5. Delete Complaint",
            "0. Back to Main Menu"
    };

    private static final String[] ANALYTICS_MENU = {
            "1. Hostel Analytics Dashboard",
            "2. Export Monthly Reports (CSV)",
            "0. Back to Main Menu"
    };

    @FunctionalInterface
    private interface Action {
        void run() throws Exception;
    }

    public static void main(String[] args) {
        ConsoleUI.setupConsole();
        try {
            while (true) {
                int choice = ConsoleUI.showMenu(
                        "HOSTEL MANAGEMENT SYSTEM v2", buildLiveStatsBanner(), MAIN_MENU, 0, 6);
                switch (choice) {
                    case 1 -> roomMenu();
                    case 2 -> studentMenu();
                    case 3 -> allotmentMenu();
                    case 4 -> feeMenu();
                    case 5 -> complaintMenu();
                    case 6 -> analyticsMenu();
                    case 0 -> {
                        ConsoleUI.restoreConsole();
                        System.out.println("\n" + ConsoleUI.GREEN
                                + "Thank you for using Hostel Management System!" + ConsoleUI.RESET + "\n");
                        return;
                    }
                }
            }
        } finally {
            ConsoleUI.restoreConsole();
        }
    }

    private static String buildLiveStatsBanner() {
        try {
            List<Room> rooms = service.getAllRooms();
            int allottedStudents = service.getActiveAllotmentCount();
            int openComplaints = service.getOpenComplaintCount();
            int availableBeds = 0;
            for (Room room : rooms) {
                availableBeds += Math.max(0, room.getCapacity() - room.getOccupiedBeds());
            }
            return ConsoleUI.formatStatsBanner(rooms.size(), availableBeds, allottedStudents, openComplaints);
        } catch (SQLException e) {
            return ConsoleUI.YELLOW + "Live stats unavailable (Database Error)" + ConsoleUI.RESET;
        }
    }

    private static void executeSafely(Action action) {
        try {
            action.run();
        } catch (RoomFullException | StudentNotFoundException | StudentAlreadyAllottedException
                | IllegalArgumentException e) {
            ConsoleUI.printError("Error: " + e.getMessage());
            ConsoleUI.waitForEnter();
        } catch (SQLException e) {
            ConsoleUI.printError("Database Error: " + e.getMessage());
            ConsoleUI.waitForEnter();
        } catch (Exception e) {
            ConsoleUI.printError("Unexpected Error: " + e.getMessage());
            ConsoleUI.waitForEnter();
        }
    }

    // --- 1. Room Management ---

    private static void roomMenu() {
        while (true) {
            int choice = ConsoleUI.showMenu("ROOM MANAGEMENT", null, ROOM_MENU, 0, 5);
            if (choice == 0) {
                return;
            }
            executeSafely(() -> {
                switch (choice) {
                    case 1 -> addRoom();
                    case 2 -> {
                        ConsoleUI.printRoomsTable("ALL ROOMS", service.getAllRooms(), "No rooms found.");
                        ConsoleUI.waitForEnter();
                    }
                    case 3 -> {
                        ConsoleUI.printRoomsTable("AVAILABLE ROOMS", service.getAvailableRooms(),
                                "No available rooms.");
                        ConsoleUI.waitForEnter();
                    }
                    case 4 -> updateRoom();
                    case 5 -> deleteRoom();
                }
            });
        }
    }

    private static void addRoom() throws SQLException {
        List<FormField> fields = List.of(
                new FormField("Block (e.g., A, B, C)", ConsoleUI.blockValidator()),
                new FormField("Room Number (e.g., 101)", ConsoleUI.roomNumberValidator()),
                new FormField("Room Type (SINGLE/DOUBLE/TRIPLE)", ConsoleUI.roomTypeValidator()),
                new FormField("Monthly Rent (₹)", ConsoleUI.positiveDouble("Monthly Rent")));

        String[] inputs = ConsoleUI.showForm("ADD NEW ROOM", fields);
        if (inputs == null) {
            return;
        }

        String fullRoomNumber = inputs[0].toUpperCase() + "-" + inputs[1];
        String type = inputs[2].toUpperCase();
        int capacity = HostelService.deriveCapacity(type);
        double rent = Double.parseDouble(inputs[3]);

        service.addRoom(new Room(fullRoomNumber, type, capacity, rent));
        ConsoleUI.printSuccess(
                "Room " + fullRoomNumber + " (" + type + ", Capacity: " + capacity + ") added successfully.");
        ConsoleUI.waitForEnter();
    }

    private static void updateRoom() throws SQLException {
        List<Room> rooms = service.getAllRooms();
        if (rooms.isEmpty()) {
            ConsoleUI.printMessageBox("UPDATE ROOM", "No rooms available to update.", ConsoleUI.YELLOW);
            ConsoleUI.waitForEnter();
            return;
        }

        Map<Integer, Room> roomById = rooms.stream()
                .collect(Collectors.toMap(Room::getRoomId, r -> r));
        List<FormField> fields = List.of(
                new FormField("Room ID", idInSetValidator("Room ID", roomById.keySet(), "rooms")),
                new FormField("New Block (Enter to keep)", ConsoleUI.allowBlankOr(ConsoleUI.blockValidator())),
                new FormField("New Room No (Enter to keep)", ConsoleUI.allowBlankOr(ConsoleUI.roomNumberValidator())),
                new FormField("New Type (SINGLE/DOUBLE/TRIPLE, Enter to keep)",
                        ConsoleUI.allowBlankOr(ConsoleUI.roomTypeValidator())),
                new FormField("New Rent ₹ (Enter to keep)",
                        ConsoleUI.allowBlankOr(ConsoleUI.positiveDouble("Monthly Rent"))));

        String[] inputs = ConsoleUI.showFormWithReferenceTable(
                "UPDATE ROOM", "EXISTING ROOMS",
                new String[] { "ID", "Room No", "Type", "Beds", "Monthly Rent" },
                buildRoomRefRows(rooms), fields);
        if (inputs == null) {
            return;
        }

        int roomId = Integer.parseInt(inputs[0]);
        Room existing = roomById.get(roomId);
        String newRoomNo = resolveUpdatedRoomNumber(existing.getRoomNumber(), inputs[1], inputs[2]);
        String newType = inputs[3].isEmpty() ? null : inputs[3].toUpperCase();
        Double newRent = inputs[4].isEmpty() ? null : Double.parseDouble(inputs[4]);

        Room updated = service.updateRoom(roomId, newRoomNo, newType, newRent);
        ConsoleUI.printSuccess("Room " + updated.getRoomNumber() + " updated (" + updated.getRoomType()
                + ", Capacity: " + updated.getCapacity() + ", Rent: ₹"
                + String.format("%,.2f", updated.getMonthlyRent()) + ").");
        ConsoleUI.waitForEnter();
    }

    private static String resolveUpdatedRoomNumber(String existingRoomNo, String newBlock, String newNum) {
        if (newBlock.isEmpty() && newNum.isEmpty()) {
            return null;
        }
        int dash = existingRoomNo.indexOf('-');
        String currentBlock = dash > 0 ? existingRoomNo.substring(0, dash) : "";
        String currentNum = dash > 0 ? existingRoomNo.substring(dash + 1) : existingRoomNo;

        String block = newBlock.isEmpty() ? currentBlock : newBlock.toUpperCase();
        String num = newNum.isEmpty() ? currentNum : newNum;
        if (block.isEmpty()) {
            throw new IllegalArgumentException(
                    "Existing room '" + existingRoomNo + "' has no block prefix; please specify New Block.");
        }
        return block + "-" + num;
    }

    private static void deleteRoom() throws SQLException {
        List<Room> rooms = service.getAllRooms();
        if (rooms.isEmpty()) {
            ConsoleUI.printMessageBox("DELETE ROOM", "No rooms available to delete.", ConsoleUI.YELLOW);
            ConsoleUI.waitForEnter();
            return;
        }

        Set<Integer> validIds = rooms.stream().map(Room::getRoomId).collect(Collectors.toSet());
        List<FormField> fields = List.of(
                new FormField("Room ID to Delete", idInSetValidator("Room ID", validIds, "rooms")),
                new FormField("Confirm Delete (Y/N)", ConsoleUI.yesNoValidator()));

        String[] inputs = ConsoleUI.showFormWithReferenceTable(
                "DELETE ROOM", "EXISTING ROOMS",
                new String[] { "ID", "Room No", "Type", "Beds", "Monthly Rent" },
                buildRoomRefRows(rooms), fields);
        if (inputs == null || !inputs[1].equalsIgnoreCase("Y") && !inputs[1].equalsIgnoreCase("YES")) {
            return;
        }

        service.deleteRoom(Integer.parseInt(inputs[0]));
        ConsoleUI.printSuccess("Room deleted successfully.");
        ConsoleUI.waitForEnter();
    }

    // --- 2. Student Management ---

    private static void studentMenu() {
        while (true) {
            int choice = ConsoleUI.showMenu("STUDENT MANAGEMENT", null, STUDENT_MENU, 0, 4);
            if (choice == 0) {
                return;
            }
            executeSafely(() -> {
                switch (choice) {
                    case 1 -> registerStudent();
                    case 2 -> {
                        ConsoleUI.printStudentsTable(
                                "REGISTERED STUDENTS",
                                service.getAllStudents(),
                                service.getStudentRoomAllotments(),
                                "No students registered.");
                        ConsoleUI.waitForEnter();
                    }
                    case 3 -> updateStudent();
                    case 4 -> deleteStudent();
                }
            });
        }
    }

    private static void registerStudent() throws SQLException {
        List<FormField> fields = List.of(
                new FormField("Full Name", ConsoleUI.fullNameValidator()),
                new FormField("Phone (10 digits)", ConsoleUI.phoneValidator("Phone")),
                new FormField("Email", ConsoleUI.emailValidator()),
                new FormField("Guardian Phone (10 digits)", ConsoleUI.guardianPhoneValidator(1)));

        String[] inputs = ConsoleUI.showForm("REGISTER STUDENT", fields);
        if (inputs == null) {
            return;
        }

        service.registerStudent(new Student(inputs[0], inputs[1], inputs[2], inputs[3], LocalDate.now()));
        ConsoleUI.printSuccess("Student " + inputs[0] + " registered successfully.");
        ConsoleUI.waitForEnter();
    }

    private static void updateStudent() throws SQLException, StudentNotFoundException {
        List<Student> students = service.getAllStudents();
        if (students.isEmpty()) {
            ConsoleUI.printMessageBox("UPDATE STUDENT", "No students registered.", ConsoleUI.YELLOW);
            ConsoleUI.waitForEnter();
            return;
        }

        Map<Integer, Student> studentById = students.stream()
                .collect(Collectors.toMap(Student::getStudentId, s -> s));
        List<FormField> fields = List.of(
                new FormField("Student ID",
                        idInSetValidator("Student ID", studentById.keySet(), "registered students")),
                new FormField("Full Name (Enter to keep)", ConsoleUI.allowBlankOr(ConsoleUI.fullNameValidator())),
                new FormField("Phone (10 digits, Enter to keep)",
                        ConsoleUI.allowBlankOr(ConsoleUI.phoneValidator("Phone"))),
                new FormField("Email (Enter to keep)", ConsoleUI.allowBlankOr(ConsoleUI.emailValidator())),
                new FormField("Guardian Phone (Enter to keep)",
                        ConsoleUI.allowBlankOr(ConsoleUI.guardianPhoneValidator(2))),
                new FormField("Status (ACTIVE/LEFT, Enter to keep)",
                        ConsoleUI.allowBlankOr(ConsoleUI.studentStatusValidator())));

        String[] inputs = ConsoleUI.showFormWithReferenceTable(
                "UPDATE STUDENT", "REGISTERED STUDENTS",
                new String[] { "ID", "Full Name", "Phone", "Guardian Phone", "Email", "Status" },
                buildStudentRefRows(students), fields);
        if (inputs == null) {
            return;
        }

        int studentId = Integer.parseInt(inputs[0]);
        Student existing = studentById.get(studentId);
        String fullName = inputs[1].isEmpty() ? existing.getFullName() : inputs[1];
        String phone = inputs[2].isEmpty() ? existing.getPhone() : inputs[2];
        String email = inputs[3].isEmpty() ? existing.getEmail() : inputs[3];
        String guardianPhone = inputs[4].isEmpty() ? existing.getGuardianPhone() : inputs[4];
        String status = inputs[5].isEmpty() ? existing.getStatus() : inputs[5].toUpperCase();

        if (phone.equals(guardianPhone)) {
            throw new IllegalArgumentException("Guardian Phone cannot be the same as Student Phone.");
        }

        service.updateStudent(studentId, fullName, phone, email, guardianPhone, status);
        ConsoleUI.printSuccess("Student " + fullName + " updated successfully.");
        ConsoleUI.waitForEnter();
    }

    private static void deleteStudent() throws SQLException, StudentNotFoundException {
        List<Student> students = service.getAllStudents();
        if (students.isEmpty()) {
            ConsoleUI.printMessageBox("DELETE STUDENT", "No students registered.", ConsoleUI.YELLOW);
            ConsoleUI.waitForEnter();
            return;
        }

        Set<Integer> validIds = students.stream().map(Student::getStudentId).collect(Collectors.toSet());
        List<FormField> fields = List.of(
                new FormField("Student ID to Delete", idInSetValidator("Student ID", validIds, "registered students")),
                new FormField("Confirm Delete (Y/N)", ConsoleUI.yesNoValidator()));

        String[] inputs = ConsoleUI.showFormWithReferenceTable(
                "DELETE STUDENT", "REGISTERED STUDENTS",
                new String[] { "ID", "Full Name", "Phone", "Guardian Phone", "Email", "Status" },
                buildStudentRefRows(students), fields);
        if (inputs == null || (!inputs[1].equalsIgnoreCase("Y") && !inputs[1].equalsIgnoreCase("YES"))) {
            return;
        }

        service.deleteStudent(Integer.parseInt(inputs[0]));
        ConsoleUI.printSuccess("Student deleted successfully.");
        ConsoleUI.waitForEnter();
    }

    // --- 3. Allotments & Transfers ---

    private static void allotmentMenu() {
        while (true) {
            int choice = ConsoleUI.showMenu("ALLOTMENTS & TRANSFERS", null, ALLOTMENT_MENU, 0, 4);
            if (choice == 0) {
                return;
            }
            executeSafely(() -> {
                switch (choice) {
                    case 1 -> allotRoom();
                    case 2 -> {
                        ConsoleUI.printAllotmentsTable(
                                "CURRENT ALLOTMENTS", service.getActiveAllotments(), "No active room allotments.");
                        ConsoleUI.waitForEnter();
                    }
                    case 3 -> transferRoom();
                    case 4 -> vacateRoom();
                }
            });
        }
    }

    private static void allotRoom()
            throws SQLException, StudentNotFoundException, RoomFullException, StudentAlreadyAllottedException {
        List<Student> unallottedStudents = service.getUnallottedActiveStudents();
        if (unallottedStudents.isEmpty()) {
            ConsoleUI.printMessageBox(
                    "ALLOT ROOM TO STUDENT", "No unallotted active students available.", ConsoleUI.YELLOW);
            ConsoleUI.waitForEnter();
            return;
        }

        List<Room> availableRooms = service.getAvailableRooms();
        if (availableRooms.isEmpty()) {
            ConsoleUI.printMessageBox(
                    "ALLOT ROOM TO STUDENT", "No available rooms with vacant beds.", ConsoleUI.YELLOW);
            ConsoleUI.waitForEnter();
            return;
        }

        Set<Integer> validStudentIds = unallottedStudents.stream()
                .map(Student::getStudentId).collect(Collectors.toSet());
        Set<Integer> validRoomIds = availableRooms.stream()
                .map(Room::getRoomId).collect(Collectors.toSet());

        List<FormField> fields = List.of(
                new FormField("Student ID",
                        idInSetValidator("Student ID", validStudentIds, "available unallotted students")),
                new FormField("Room ID", idInSetValidator("Room ID", validRoomIds, "available rooms")));

        String[] inputs = ConsoleUI.showAllotmentForm(
                "ALLOT ROOM TO STUDENT", unallottedStudents, availableRooms, fields);
        if (inputs == null) {
            return;
        }

        service.assignRoomToStudent(Integer.parseInt(inputs[0]), Integer.parseInt(inputs[1]));
        ConsoleUI.printSuccess("Room allotted successfully.");
        ConsoleUI.waitForEnter();
    }

    private static void transferRoom() throws SQLException, StudentNotFoundException, RoomFullException {
        List<AllotmentView> allotments = service.getActiveAllotments();
        if (allotments.isEmpty()) {
            ConsoleUI.printMessageBox("TRANSFER ROOM", "No active allotments available to transfer.", ConsoleUI.YELLOW);
            ConsoleUI.waitForEnter();
            return;
        }

        List<Room> availableRooms = service.getAvailableRooms();
        if (availableRooms.isEmpty()) {
            ConsoleUI.printMessageBox("TRANSFER ROOM", "No available rooms with vacant beds.", ConsoleUI.YELLOW);
            ConsoleUI.waitForEnter();
            return;
        }

        Set<Integer> validStudentIds = allotments.stream().map(AllotmentView::studentId).collect(Collectors.toSet());
        Set<Integer> validRoomIds = availableRooms.stream().map(Room::getRoomId).collect(Collectors.toSet());

        List<FormField> fields = List.of(
                new FormField("Student ID",
                        idInSetValidator("Student ID", validStudentIds, "currently allotted students")),
                new FormField("New Room ID", idInSetValidator("Room ID", validRoomIds, "available rooms")));

        String[] inputs = ConsoleUI.showTransferForm("TRANSFER ROOM", allotments, availableRooms, fields);
        if (inputs == null) {
            return;
        }

        service.transferStudentRoom(Integer.parseInt(inputs[0]), Integer.parseInt(inputs[1]));
        ConsoleUI.printSuccess("Student transferred to the new room successfully.");
        ConsoleUI.waitForEnter();
    }

    private static void vacateRoom() throws SQLException, StudentNotFoundException {
        List<AllotmentView> allotments = service.getActiveAllotments();
        if (allotments.isEmpty()) {
            ConsoleUI.printMessageBox("VACATE ROOM / CHECK-OUT", "No active allotments to vacate.", ConsoleUI.YELLOW);
            ConsoleUI.waitForEnter();
            return;
        }

        Set<Integer> validStudentIds = allotments.stream().map(AllotmentView::studentId).collect(Collectors.toSet());
        List<String[]> refRows = new ArrayList<>();
        for (AllotmentView a : allotments) {
            refRows.add(new String[] {
                    String.valueOf(a.studentId()),
                    a.studentName(),
                    ConsoleUI.BOLD_CYAN + a.roomNumber() + ConsoleUI.RESET,
                    a.roomType(),
                    a.allottedDate() != null ? a.allottedDate().toString() : "-"
            });
        }

        List<FormField> fields = List.of(
                new FormField("Student ID", idInSetValidator("Student ID", validStudentIds, "active allotments")),
                new FormField("Mark Student as LEFT? (Y/N)", ConsoleUI.yesNoValidator()));

        String[] inputs = ConsoleUI.showFormWithReferenceTable(
                "VACATE ROOM / CHECK-OUT", "CURRENT ACTIVE ALLOTMENTS",
                new String[] { "Student ID", "Student Name", "Room No", "Type", "Allotted Date" },
                refRows, fields);
        if (inputs == null) {
            return;
        }

        boolean markLeft = inputs[1].equalsIgnoreCase("Y") || inputs[1].equalsIgnoreCase("YES");
        service.vacateStudentRoom(Integer.parseInt(inputs[0]), markLeft);
        ConsoleUI.printSuccess(markLeft
                ? "Room vacated and student marked as LEFT."
                : "Room vacated successfully (student remains ACTIVE).");
        ConsoleUI.waitForEnter();
    }

    // --- 4. Fee Tracking ---

    private static void feeMenu() {
        while (true) {
            int choice = ConsoleUI.showMenu("FEE TRACKING", null, FEE_MENU, 0, 4);
            if (choice == 0) {
                return;
            }
            executeSafely(() -> {
                switch (choice) {
                    case 1 -> recordFeePayment();
                    case 2 -> {
                        ConsoleUI.printPendingDuesTable("CURRENT MONTH PENDING DUES", service.getPendingDuesSorted());
                        ConsoleUI.waitForEnter();
                    }
                    case 3 -> {
                        ConsoleUI.printPaymentHistoryTable(
                                "FEE PAYMENT HISTORY", service.getPaymentHistory(null),
                                "No fee payments recorded yet.");
                        ConsoleUI.waitForEnter();
                    }
                    case 4 -> deleteFeePayment();
                }
            });
        }
    }

    private static void recordFeePayment() throws SQLException, StudentNotFoundException {
        List<PendingDueView> dues = new ArrayList<>(service.getPendingDuesSorted());
        if (dues.isEmpty()) {
            ConsoleUI.printMessageBox(
                    "RECORD FEE PAYMENT", "No active allotted students found for fee collection.", ConsoleUI.YELLOW);
            ConsoleUI.waitForEnter();
            return;
        }
        dues.sort(java.util.Comparator.comparingInt(PendingDueView::studentId));

        Map<Integer, PendingDueView> dueByStudentId = dues.stream()
                .collect(Collectors.toMap(PendingDueView::studentId, d -> d));
        List<String[]> refRows = new ArrayList<>();
        for (PendingDueView d : dues) {
            refRows.add(new String[] {
                    String.valueOf(d.studentId()),
                    d.fullName(),
                    ConsoleUI.BOLD_CYAN + d.roomNumber() + ConsoleUI.RESET,
                    String.format("₹%,.2f", d.monthlyRent()),
                    String.format("₹%,.2f", d.totalPaid()),
                    (d.pendingAmount() > 0 ? ConsoleUI.RED : ConsoleUI.GREEN)
                            + String.format("₹%,.2f", d.pendingAmount()) + ConsoleUI.RESET,
                    d.paymentStatus()
            });
        }

        String currentMonth = YearMonth.now().toString();
        Function<String, String> positiveAmount = ConsoleUI.positiveDouble("Amount Paid");
        List<FormField> fields = List.of(
                new FormField("Student ID", input -> {
                    String err = idInSetValidator("Student ID", dueByStudentId.keySet(), "active allotted students")
                            .apply(input);
                    if (err != null) {
                        return err;
                    }
                    PendingDueView due = dueByStudentId.get(Integer.parseInt(input));
                    return due.pendingAmount() <= 0
                            ? "Student " + due.fullName() + " has already paid full rent for " + currentMonth + "."
                            : null;
                }),
                new FormField("Amount Paid (₹)", (input, prev) -> {
                    String err = positiveAmount.apply(input);
                    if (err != null) {
                        return err;
                    }
                    if (prev != null && prev[0] != null) {
                        PendingDueView due = dueByStudentId.get(Integer.parseInt(prev[0]));
                        double amt = Double.parseDouble(input);
                        if (due != null && amt > due.pendingAmount() + 0.001) {
                            return "Amount cannot exceed pending due of ₹"
                                    + String.format("%,.2f", due.pendingAmount()) + ".";
                        }
                    }
                    return null;
                }),
                new FormField("Mode (CASH/UPI/CARD/BANK_TRANSFER)", ConsoleUI.paymentModeValidator()),
                new FormField("Remarks (max 36 chars, '-' for none)", ConsoleUI.optionalRemarksValidator()));

        String[] inputs = ConsoleUI.showFormWithReferenceTable(
                "RECORD FEE PAYMENT (" + currentMonth + ")",
                "CURRENT MONTH PENDING DUES (" + currentMonth + ")",
                new String[] { "ID", "Student Name", "Room", "Rent", "Paid", "Pending", "Status" },
                refRows, fields);
        if (inputs == null) {
            return;
        }

        double amount = Double.parseDouble(inputs[1]);
        service.recordFeePayment(
                Integer.parseInt(inputs[0]),
                currentMonth,
                amount,
                inputs[2].toUpperCase(),
                inputs[3]);
        ConsoleUI.printSuccess("Fee payment of ₹" + String.format("%,.2f", amount)
                + " for " + currentMonth + " recorded successfully.");
        ConsoleUI.waitForEnter();
    }

    private static void deleteFeePayment() throws SQLException {
        List<FeePayment> payments = service.getPaymentHistory(null);
        if (payments.isEmpty()) {
            ConsoleUI.printMessageBox("DELETE FEE PAYMENT", "No fee payments recorded to delete.", ConsoleUI.YELLOW);
            ConsoleUI.waitForEnter();
            return;
        }

        Set<Integer> validIds = payments.stream().map(FeePayment::paymentId).collect(Collectors.toSet());
        List<String[]> refRows = new ArrayList<>();
        for (FeePayment p : payments) {
            refRows.add(new String[] {
                    String.valueOf(p.paymentId()),
                    p.studentName() != null ? p.studentName() : String.valueOf(p.studentId()),
                    p.billingMonth(),
                    ConsoleUI.GREEN + String.format("₹%,.2f", p.amountPaid()) + ConsoleUI.RESET,
                    p.paymentMode(),
                    p.remarks() != null && !p.remarks().isBlank() ? p.remarks() : "-"
            });
        }

        List<FormField> fields = List.of(
                new FormField("Pay ID to Delete", idInSetValidator("Pay ID", validIds, "fee payment history")),
                new FormField("Confirm Delete (Y/N)", ConsoleUI.yesNoValidator()));

        String[] inputs = ConsoleUI.showFormWithReferenceTable(
                "DELETE FEE PAYMENT", "FEE PAYMENT HISTORY",
                new String[] { "Pay ID", "Student Name", "Month", "Amount", "Mode", "Remarks" },
                refRows, fields);
        if (inputs == null || (!inputs[1].equalsIgnoreCase("Y") && !inputs[1].equalsIgnoreCase("YES"))) {
            return;
        }

        service.deleteFeePayment(Integer.parseInt(inputs[0]));
        ConsoleUI.printSuccess("Fee payment #" + inputs[0] + " deleted successfully.");
        ConsoleUI.waitForEnter();
    }

    // --- 5. Complaint Desk ---

    private static void complaintMenu() {
        while (true) {
            int choice = ConsoleUI.showMenu("COMPLAINT DESK", null, COMPLAINT_MENU, 0, 5);
            if (choice == 0) {
                return;
            }
            executeSafely(() -> {
                switch (choice) {
                    case 1 -> logComplaint();
                    case 2 -> {
                        ConsoleUI.printComplaintsTable(
                                "OPEN COMPLAINTS",
                                service.getPrioritizedOpenComplaints(),
                                false,
                                "No open complaints.");
                        ConsoleUI.waitForEnter();
                    }
                    case 3 -> updateComplaintStatus();
                    case 4 -> {
                        ConsoleUI.printComplaintsTable(
                                "ALL COMPLAINTS HISTORY",
                                service.getAllComplaints(),
                                true,
                                "No complaints logged yet.");
                        ConsoleUI.waitForEnter();
                    }
                    case 5 -> deleteComplaint();
                }
            });
        }
    }

    private static void logComplaint() throws SQLException, StudentNotFoundException {
        List<Student> activeStudents = service.getActiveStudents();
        if (activeStudents.isEmpty()) {
            ConsoleUI.printMessageBox("LOG NEW COMPLAINT", "No active students registered.", ConsoleUI.YELLOW);
            ConsoleUI.waitForEnter();
            return;
        }

        Map<Integer, String> studentRooms = service.getStudentRoomAllotments();
        Set<Integer> validStudentIds = activeStudents.stream()
                .map(Student::getStudentId).collect(Collectors.toSet());
        List<String[]> refRows = new ArrayList<>();
        for (Student s : activeStudents) {
            String room = studentRooms.getOrDefault(s.getStudentId(), "Common Area");
            refRows.add(new String[] {
                    String.valueOf(s.getStudentId()),
                    s.getFullName(),
                    ConsoleUI.CYAN + room + ConsoleUI.RESET,
                    s.getPhone()
            });
        }

        List<FormField> fields = List.of(
                new FormField("Student ID", idInSetValidator("Student ID", validStudentIds, "active students")),
                new FormField("Category", ConsoleUI.complaintCategoryValidator()),
                new FormField("Priority (HIGH/MEDIUM/LOW)", ConsoleUI.complaintPriorityValidator()),
                new FormField("Description (5-36 chars)", ConsoleUI.descriptionValidator()));

        String categoryHint = ConsoleUI.MUTED_GRAY + "Categories: " + ConsoleUI.CYAN
                + "ELECTRICAL | PLUMBING | FURNITURE | CLEANING | INTERNET | OTHER" + ConsoleUI.RESET;
        String[] inputs = ConsoleUI.showFormWithReferenceTable(
                "LOG NEW COMPLAINT", "ACTIVE STUDENTS",
                new String[] { "ID", "Full Name", "Room", "Phone" },
                refRows, categoryHint, fields);
        if (inputs == null) {
            return;
        }

        service.logComplaint(
                Integer.parseInt(inputs[0]), inputs[1].toUpperCase(), inputs[2].toUpperCase(), inputs[3]);
        ConsoleUI.printSuccess("Complaint logged successfully.");
        ConsoleUI.waitForEnter();
    }

    private static void updateComplaintStatus() throws SQLException {
        List<ComplaintView> openComplaints = service.getPrioritizedOpenComplaints();
        if (openComplaints.isEmpty()) {
            ConsoleUI.printMessageBox("UPDATE COMPLAINT STATUS", "No open complaints to update.", ConsoleUI.YELLOW);
            ConsoleUI.waitForEnter();
            return;
        }

        Set<Integer> validIds = openComplaints.stream()
                .map(ComplaintView::complaintId).collect(Collectors.toSet());
        List<String[]> refRows = new ArrayList<>();
        for (ComplaintView c : openComplaints) {
            refRows.add(new String[] {
                    String.valueOf(c.complaintId()),
                    c.studentName(),
                    c.roomNumber(),
                    c.category(),
                    c.priority(),
                    c.status(),
                    c.description()
            });
        }

        List<FormField> fields = List.of(
                new FormField("Complaint ID", idInSetValidator("Complaint ID", validIds, "open complaints")),
                new FormField("New Status (IN_PROGRESS/RESOLVED)", ConsoleUI.complaintStatusUpdateValidator()));

        String[] inputs = ConsoleUI.showFormWithReferenceTable(
                "UPDATE COMPLAINT STATUS", "OPEN COMPLAINTS (PRIORITY ORDER)",
                new String[] { "ID", "Student", "Room", "Category", "Priority", "Status", "Description" },
                refRows, fields);
        if (inputs == null) {
            return;
        }

        service.updateComplaintStatus(Integer.parseInt(inputs[0]), inputs[1].toUpperCase());
        ConsoleUI.printSuccess("Complaint #" + inputs[0] + " updated to " + inputs[1].toUpperCase() + ".");
        ConsoleUI.waitForEnter();
    }

    private static void deleteComplaint() throws SQLException {
        List<ComplaintView> complaints = service.getAllComplaints();
        if (complaints.isEmpty()) {
            ConsoleUI.printMessageBox("DELETE COMPLAINT", "No complaints logged to delete.", ConsoleUI.YELLOW);
            ConsoleUI.waitForEnter();
            return;
        }

        Set<Integer> validIds = complaints.stream().map(ComplaintView::complaintId).collect(Collectors.toSet());
        List<String[]> refRows = new ArrayList<>();
        for (ComplaintView c : complaints) {
            refRows.add(new String[] {
                    String.valueOf(c.complaintId()),
                    c.studentName(),
                    c.roomNumber(),
                    c.category(),
                    c.priority(),
                    c.status(),
                    c.description()
            });
        }

        List<FormField> fields = List.of(
                new FormField("Complaint ID to Delete", idInSetValidator("Complaint ID", validIds, "complaints")),
                new FormField("Confirm Delete (Y/N)", ConsoleUI.yesNoValidator()));

        String[] inputs = ConsoleUI.showFormWithReferenceTable(
                "DELETE COMPLAINT", "ALL COMPLAINTS",
                new String[] { "ID", "Student", "Room", "Category", "Priority", "Status", "Description" },
                refRows, fields);
        if (inputs == null || (!inputs[1].equalsIgnoreCase("Y") && !inputs[1].equalsIgnoreCase("YES"))) {
            return;
        }

        service.deleteComplaint(Integer.parseInt(inputs[0]));
        ConsoleUI.printSuccess("Complaint #" + inputs[0] + " deleted successfully.");
        ConsoleUI.waitForEnter();
    }

    // --- 6. Analytics, DB Info & CSV Reports ---

    private static void analyticsMenu() {
        while (true) {
            int choice = ConsoleUI.showMenu("ANALYTICS & REPORTS", null, ANALYTICS_MENU, 0, 2);
            if (choice == 0) {
                return;
            }
            executeSafely(() -> {
                switch (choice) {
                    case 1 -> {
                        ConsoleUI.printAnalyticsDashboard(service.getAnalyticsSummary());
                        ConsoleUI.waitForEnter();
                    }
                    case 2 -> {
                        List<ReportExporter.ExportResult> results = ReportExporter.exportMonthlyReports(service);
                        ConsoleUI.printExportResultsTable(results);
                        ConsoleUI.waitForEnter();
                    }
                }
            });
        }
    }

    // --- Shared Reference & Validator Helpers ---

    private static List<String[]> buildRoomRefRows(List<Room> rooms) {
        List<String[]> rows = new ArrayList<>();
        for (Room r : rooms) {
            rows.add(new String[] {
                    String.valueOf(r.getRoomId()),
                    ConsoleUI.BOLD_WHITE + r.getRoomNumber() + ConsoleUI.RESET,
                    r.getRoomType(),
                    r.getOccupiedBeds() + "/" + r.getCapacity(),
                    ConsoleUI.GREEN + String.format("₹%,.2f", r.getMonthlyRent()) + ConsoleUI.RESET
            });
        }
        return rows;
    }

    private static List<String[]> buildStudentRefRows(List<Student> students) {
        List<String[]> rows = new ArrayList<>();
        for (Student s : students) {
            rows.add(new String[] {
                    String.valueOf(s.getStudentId()),
                    s.getFullName(),
                    s.getPhone(),
                    s.getGuardianPhone(),
                    s.getEmail() != null ? s.getEmail() : "-",
                    s.getStatus()
            });
        }
        return rows;
    }

    private static Function<String, String> idInSetValidator(String label, Set<Integer> validIds, String listName) {
        Function<String, String> positiveCheck = ConsoleUI.positiveInt(label);
        return input -> {
            String err = positiveCheck.apply(input);
            if (err != null) {
                return err;
            }
            int id = Integer.parseInt(input);
            return validIds.contains(id) ? null : label + " " + id + " is not in the " + listName + " list.";
        };
    }
}
