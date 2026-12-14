package com.hostel.service;

import com.hostel.dao.AllotmentDAO;
import com.hostel.dao.RoomDAO;
import com.hostel.dao.StudentDAO;
import com.hostel.exception.RoomFullException;
import com.hostel.exception.StudentAlreadyAllottedException;
import com.hostel.exception.StudentNotFoundException;
import com.hostel.model.AllotmentView;
import com.hostel.model.Room;
import com.hostel.model.Student;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class HostelService {
    private final RoomDAO roomDAO = new RoomDAO();
    private final StudentDAO studentDAO = new StudentDAO();
    private final AllotmentDAO allotmentDAO = new AllotmentDAO();

    private static final int MYSQL_DUPLICATE_ENTRY_CODE = 1062;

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

    public List<AllotmentView> getActiveAllotments() throws SQLException {
        return allotmentDAO.getActiveAllotments();
    }

    public int getActiveAllotmentCount() throws SQLException {
        return allotmentDAO.getActiveAllotments().size();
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
}
