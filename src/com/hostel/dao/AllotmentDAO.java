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

    // Triggers trg_allotments_after_insert / update / delete keep rooms.occupied_beds in sync.
    public void allotRoom(int studentId, int roomId) throws SQLException {
        String sql = "INSERT INTO allotments (student_id, room_id, allotted_date) VALUES (?, ?, ?)";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, studentId);
            ps.setInt(2, roomId);
            ps.setDate(3, Date.valueOf(LocalDate.now()));
            ps.executeUpdate();
        }
    }

    public boolean vacateRoom(int studentId, boolean markStudentLeft) throws SQLException {
        String vacateSql = "UPDATE allotments SET vacated_date = ? WHERE student_id = ? AND vacated_date IS NULL";
        String statusSql = "UPDATE students SET status = 'LEFT' WHERE student_id = ?";

        Connection conn = null;
        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            int updated;
            try (PreparedStatement ps = conn.prepareStatement(vacateSql)) {
                ps.setDate(1, Date.valueOf(LocalDate.now()));
                ps.setInt(2, studentId);
                updated = ps.executeUpdate();
            }

            if (updated == 0) {
                conn.rollback();
                return false;
            }

            if (markStudentLeft) {
                try (PreparedStatement ps = conn.prepareStatement(statusSql)) {
                    ps.setInt(1, studentId);
                    ps.executeUpdate();
                }
            }

            conn.commit();
            return true;
        } catch (SQLException e) {
            rollbackQuietly(conn);
            throw e;
        } finally {
            closeTransactionalConnection(conn);
        }
    }

    public boolean transferRoom(int studentId, int newRoomId) throws SQLException {
        String vacateSql = "UPDATE allotments SET vacated_date = ? WHERE student_id = ? AND vacated_date IS NULL";
        String insertSql = "INSERT INTO allotments (student_id, room_id, allotted_date) VALUES (?, ?, ?)";

        Connection conn = null;
        try {
            conn = DBConnection.getConnection();
            conn.setAutoCommit(false);

            LocalDate today = LocalDate.now();
            int vacated;
            try (PreparedStatement ps = conn.prepareStatement(vacateSql)) {
                ps.setDate(1, Date.valueOf(today));
                ps.setInt(2, studentId);
                vacated = ps.executeUpdate();
            }

            if (vacated == 0) {
                conn.rollback();
                return false;
            }

            try (PreparedStatement ps = conn.prepareStatement(insertSql)) {
                ps.setInt(1, studentId);
                ps.setInt(2, newRoomId);
                ps.setDate(3, Date.valueOf(today));
                ps.executeUpdate();
            }

            conn.commit();
            return true;
        } catch (SQLException e) {
            rollbackQuietly(conn);
            throw e;
        } finally {
            closeTransactionalConnection(conn);
        }
    }

    public boolean hasActiveAllotment(int studentId) throws SQLException {
        return getActiveRoomIdForStudent(studentId) != null;
    }

    public Integer getActiveRoomIdForStudent(int studentId) throws SQLException {
        String sql = "SELECT room_id FROM allotments WHERE student_id = ? AND vacated_date IS NULL LIMIT 1";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, studentId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt("room_id") : null;
            }
        }
    }

    public int getActiveAllotmentCount() throws SQLException {
        String sql = "SELECT COUNT(*) FROM allotments WHERE vacated_date IS NULL";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    public List<AllotmentView> getActiveAllotments() throws SQLException {
        List<AllotmentView> allotments = new ArrayList<>();
        String sql = "SELECT a.allotment_id, s.student_id, s.full_name, r.room_number, r.room_type, a.allotted_date "
                + "FROM allotments a "
                + "INNER JOIN students s ON a.student_id = s.student_id "
                + "INNER JOIN rooms r ON a.room_id = r.room_id "
                + "WHERE a.vacated_date IS NULL "
                + "ORDER BY a.allotment_id ASC";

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
        String sql = "SELECT a.student_id, r.room_number "
                + "FROM allotments a "
                + "JOIN rooms r ON a.room_id = r.room_id "
                + "WHERE a.vacated_date IS NULL "
                + "ORDER BY a.allotment_id ASC";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                studentRooms.put(rs.getInt("student_id"), rs.getString("room_number"));
            }
        }
        return studentRooms;
    }

    private static void rollbackQuietly(Connection conn) {
        if (conn != null) {
            try {
                conn.rollback();
            } catch (SQLException ignored) {
                // Preserve original exception
            }
        }
    }

    private static void closeTransactionalConnection(Connection conn) {
        if (conn != null) {
            try {
                conn.setAutoCommit(true);
            } catch (SQLException ignored) {
                // Best-effort reset before close
            }
            try {
                conn.close();
            } catch (SQLException ignored) {
                // Best-effort close
            }
        }
    }
}
