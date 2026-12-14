package com.hostel.main;

import com.hostel.exception.RoomFullException;
import com.hostel.exception.StudentAlreadyAllottedException;
import com.hostel.exception.StudentNotFoundException;
import com.hostel.model.Room;
import com.hostel.model.Student;
import com.hostel.service.HostelService;
import com.hostel.util.ConsoleUI;
import com.hostel.util.ConsoleUI.FormField;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

public class MainApp {
    private static final HostelService service = new HostelService();

    private static final String[] MENU_OPTIONS = {
            "1. Add New Room",
            "2. View All Rooms",
            "3. View Available Rooms",
            "4. Register Student",
            "5. View All Students",
            "6. Allot Room to Student",
            "7. View Current Allotments",
            "0. Exit"
    };

    public static void main(String[] args) {
        ConsoleUI.setupConsole();

        try {
            while (true) {
                String statsBanner = buildLiveStatsBanner();
                int choice = ConsoleUI.showMenu("HOSTEL MANAGEMENT SYSTEM", statsBanner, MENU_OPTIONS, 0, 7);

                try {
                    switch (choice) {
                        case 1 -> addRoom();
                        case 2 -> {
                            ConsoleUI.printRoomsTable("ALL ROOMS", service.getAllRooms(), "No rooms found.");
                            ConsoleUI.waitForEnter();
                        }
                        case 3 -> {
                            ConsoleUI.printRoomsTable("AVAILABLE ROOMS", service.getAvailableRooms(), "No available rooms.");
                            ConsoleUI.waitForEnter();
                        }
                        case 4 -> registerStudent();
                        case 5 -> {
                            ConsoleUI.printStudentsTable(
                                    "REGISTERED STUDENTS",
                                    service.getAllStudents(),
                                    service.getStudentRoomAllotments(),
                                    "No students registered."
                            );
                            ConsoleUI.waitForEnter();
                        }
                        case 6 -> allotRoom();
                        case 7 -> {
                            ConsoleUI.printAllotmentsTable(
                                    "CURRENT ALLOTMENTS",
                                    service.getActiveAllotments(),
                                    "No active room allotments."
                            );
                            ConsoleUI.waitForEnter();
                        }
                        case 0 -> {
                            ConsoleUI.restoreConsole();
                            System.out.println("\n" + ConsoleUI.GREEN + "Thank you for using Hostel Management System!" + ConsoleUI.RESET + "\n");
                            return;
                        }
                    }
                } catch (RoomFullException | StudentNotFoundException | StudentAlreadyAllottedException | IllegalArgumentException e) {
                    ConsoleUI.printError("Error: " + e.getMessage());
                    ConsoleUI.waitForEnter();
                } catch (SQLException e) {
                    ConsoleUI.printError("Database Error: " + e.getMessage());
                    ConsoleUI.waitForEnter();
                }
            }
        } finally {
            ConsoleUI.restoreConsole();
        }
    }

    private static String buildLiveStatsBanner() {
        try {
            List<Room> rooms = service.getAllRooms();
            List<Student> students = service.getAllStudents();
            int allottedStudents = service.getActiveAllotmentCount();
            int unallottedStudents = Math.max(0, students.size() - allottedStudents);

            int totalRooms = rooms.size();
            int availableBeds = 0;
            for (Room room : rooms) {
                availableBeds += Math.max(0, room.getCapacity() - room.getOccupiedBeds());
            }

            return ConsoleUI.formatStatsBanner(totalRooms, availableBeds, allottedStudents, unallottedStudents);
        } catch (SQLException e) {
            return ConsoleUI.YELLOW + "Live stats unavailable (Database Error)" + ConsoleUI.RESET;
        }
    }

    private static void addRoom() throws SQLException {
        List<FormField> fields = List.of(
                new FormField("Block (e.g., A, B, C)", ConsoleUI.blockValidator()),
                new FormField("Room Number (e.g., 101)", ConsoleUI.roomNumberValidator()),
                new FormField("Room Type (SINGLE/DOUBLE/TRIPLE)", ConsoleUI.roomTypeValidator()),
                new FormField("Monthly Rent (₹)", ConsoleUI.positiveDouble("Monthly Rent"))
        );

        String[] inputs = ConsoleUI.showForm("ADD NEW ROOM", fields);
        if (inputs == null) {
            return;
        }

        String block = inputs[0].toUpperCase();
        String roomNo = inputs[1];
        String fullRoomNumber = block + "-" + roomNo;
        String type = inputs[2].toUpperCase();
        int capacity = switch (type) {
            case "SINGLE" -> 1;
            case "DOUBLE" -> 2;
            case "TRIPLE" -> 3;
            default -> throw new IllegalArgumentException("Invalid room type: " + type);
        };
        double rent = Double.parseDouble(inputs[3]);

        service.addRoom(new Room(fullRoomNumber, type, capacity, rent));
        ConsoleUI.printSuccess("Room " + fullRoomNumber + " (" + type + ", Capacity: " + capacity + ") added successfully.");
        ConsoleUI.waitForEnter();
    }

    private static void registerStudent() throws SQLException {
        List<FormField> fields = List.of(
                new FormField("Full Name", ConsoleUI.fullNameValidator()),
                new FormField("Phone (10 digits)", ConsoleUI.phoneValidator("Phone")),
                new FormField("Email", ConsoleUI.emailValidator()),
                new FormField("Guardian Phone (10 digits)", ConsoleUI.guardianPhoneValidator(1))
        );

        String[] inputs = ConsoleUI.showForm("REGISTER STUDENT", fields);
        if (inputs == null) {
            return;
        }

        String name = inputs[0];
        String phone = inputs[1];
        String email = inputs[2];
        String guardian = inputs[3];

        service.registerStudent(new Student(name, phone, email, guardian, LocalDate.now()));
        ConsoleUI.printSuccess("Student " + name + " registered successfully.");
        ConsoleUI.waitForEnter();
    }

    private static void allotRoom()
            throws SQLException, StudentNotFoundException, RoomFullException, StudentAlreadyAllottedException {
        List<Student> unallottedStudents = service.getUnallottedActiveStudents();
        if (unallottedStudents.isEmpty()) {
            ConsoleUI.printMessageBox(
                    "ALLOT ROOM TO STUDENT",
                    "No unallotted active students available.",
                    ConsoleUI.YELLOW
            );
            ConsoleUI.waitForEnter();
            return;
        }

        List<Room> availableRooms = service.getAvailableRooms();
        if (availableRooms.isEmpty()) {
            ConsoleUI.printMessageBox(
                    "ALLOT ROOM TO STUDENT",
                    "No available rooms with vacant beds.",
                    ConsoleUI.YELLOW
            );
            ConsoleUI.waitForEnter();
            return;
        }

        Set<Integer> validStudentIds = unallottedStudents.stream()
                .map(Student::getStudentId)
                .collect(Collectors.toSet());
        Set<Integer> validRoomIds = availableRooms.stream()
                .map(Room::getRoomId)
                .collect(Collectors.toSet());

        List<FormField> fields = List.of(
                new FormField("Student ID", idInSetValidator("Student ID", validStudentIds, "available unallotted students")),
                new FormField("Room ID", idInSetValidator("Room ID", validRoomIds, "available rooms"))
        );

        String[] inputs = ConsoleUI.showAllotmentForm(
                "ALLOT ROOM TO STUDENT", unallottedStudents, availableRooms, fields);
        if (inputs == null) {
            return;
        }

        service.assignRoomToStudent(Integer.parseInt(inputs[0]), Integer.parseInt(inputs[1]));
        ConsoleUI.printSuccess("Room allotted successfully.");
        ConsoleUI.waitForEnter();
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
