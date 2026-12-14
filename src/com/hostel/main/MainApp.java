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
                        default -> {
                            ConsoleUI.printError("Invalid choice.");
                            ConsoleUI.waitForEnter();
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
                new FormField("Room Number (e.g., C-101)", ConsoleUI.roomNumberValidator()),
                new FormField("Room Type (SINGLE/DOUBLE/TRIPLE)", ConsoleUI.roomTypeValidator()),
                new FormField("Capacity", ConsoleUI.roomCapacityValidator(1)),
                new FormField("Monthly Rent (₹)", ConsoleUI.positiveDouble("Monthly Rent"))
        );

        String[] inputs = ConsoleUI.showForm("ADD NEW ROOM", fields);
        if (inputs == null) {
            return;
        }

        String number = inputs[0].toUpperCase();
        String type = inputs[1].toUpperCase();
        int capacity = Integer.parseInt(inputs[2]);
        double rent = Double.parseDouble(inputs[3]);

        service.addRoom(new Room(number, type, capacity, rent));
        ConsoleUI.printSuccess("Room " + number + " added successfully.");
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
        List<FormField> fields = List.of(
                new FormField("Student ID", ConsoleUI.positiveInt("Student ID")),
                new FormField("Room ID", ConsoleUI.positiveInt("Room ID"))
        );

        String[] inputs = ConsoleUI.showForm("ALLOT ROOM TO STUDENT", fields);
        if (inputs == null) {
            return;
        }

        int studentId = Integer.parseInt(inputs[0]);
        int roomId = Integer.parseInt(inputs[1]);

        service.assignRoomToStudent(studentId, roomId);
        ConsoleUI.printSuccess("Room allotted successfully.");
        ConsoleUI.waitForEnter();
    }
}
