package com.hostel.dao;

import com.hostel.config.DBConnection;
import com.hostel.model.AllotmentView;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class AllotmentDAO {

    public void allotRoom(int studentId, int roomId) throws SQLException {
        String insertAllotment = "INSERT INTO allotments (student_id, room_id, allotted_date) VALUES (?, ?, ?)";
        String updateBeds = "UPDATE rooms SET occupied_beds = occupied_beds + 1 WHERE room_id = ?";

        Connection conn = null;
        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            try (PreparedStatement ps1 = conn.prepareStatement(insertAllotment);
                 PreparedStatement ps2 = conn.prepareStatement(updateBeds)) {

                ps1.setInt(1, studentId);
                ps1.setInt(2, roomId);
                ps1.setDate(3, Date.valueOf(LocalDate.now()));
                ps1.executeUpdate();

                ps2.setInt(1, roomId);
                ps2.executeUpdate();

                conn.commit();
            }
        } catch (SQLException e) {
            if (conn != null) conn.rollback();
            throw e;
        } finally {
            if (conn != null) {
                conn.setAutoCommit(true);
                conn.close();
            }
        }
    }

    public boolean hasActiveAllotment(int studentId) throws SQLException {
        String sql = "SELECT 1 FROM allotments WHERE student_id = ? AND vacated_date IS NULL";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, studentId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    public List<AllotmentView> getActiveAllotments() throws SQLException {
        List<AllotmentView> allotments = new ArrayList<>();
        String sql = "SELECT a.allotment_id, s.student_id, s.full_name, r.room_number, r.room_type, a.allotted_date " +
                     "FROM allotments a " +
                     "INNER JOIN students s ON a.student_id = s.student_id " +
                     "INNER JOIN rooms r ON a.room_id = r.room_id " +
                     "WHERE a.vacated_date IS NULL " +
                     "ORDER BY a.allotment_id ASC";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Date allottedDate = rs.getDate("allotted_date");
                allotments.add(new AllotmentView(
                        rs.getInt("allotment_id"),
                        rs.getInt("student_id"),
                        rs.getString("full_name"),
                        rs.getString("room_number"),
                        rs.getString("room_type"),
                        allottedDate != null ? allottedDate.toLocalDate() : null
                ));
            }
        }
        return allotments;
    }

    public Map<Integer, String> getActiveStudentRooms() throws SQLException {
        Map<Integer, String> studentRooms = new HashMap<>();
        String sql = "SELECT a.student_id, r.room_number " +
                     "FROM allotments a " +
                     "JOIN rooms r ON a.room_id = r.room_id " +
                     "WHERE a.vacated_date IS NULL " +
                     "ORDER BY a.allotment_id ASC";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                studentRooms.put(rs.getInt("student_id"), rs.getString("room_number"));
            }
        }
        return studentRooms;
    }
}
