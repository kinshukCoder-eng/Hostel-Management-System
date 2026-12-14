package com.hostel.dao;

import com.hostel.config.DBConnection;
import com.hostel.model.ComplaintView;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

public class ComplaintDAO {

    public void addComplaint(int studentId, Integer roomId, String category, String priority, String description)
            throws SQLException {
        String sql = "INSERT INTO complaints (student_id, room_id, category, priority, description) VALUES (?, ?, ?, ?, ?)";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, studentId);
            if (roomId == null) {
                ps.setNull(2, Types.INTEGER);
            } else {
                ps.setInt(2, roomId);
            }
            ps.setString(3, category);
            ps.setString(4, priority);
            ps.setString(5, description);
            ps.executeUpdate();
        }
    }

    public List<ComplaintView> getOpenComplaints() throws SQLException {
        List<ComplaintView> complaints = new ArrayList<>();
        String sql = "SELECT complaint_id, student_id, student_name, room_id, room_number, "
                + "category, priority, description, status, created_at "
                + "FROM v_open_complaints";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                complaints.add(mapRow(rs, false));
            }
        }
        return complaints;
    }

    public List<ComplaintView> getAllComplaints() throws SQLException {
        List<ComplaintView> complaints = new ArrayList<>();
        String sql = "SELECT c.complaint_id, c.student_id, s.full_name AS student_name, c.room_id, "
                + "COALESCE(r.room_number, 'Common Area') AS room_number, "
                + "c.category, c.priority, c.description, c.status, c.created_at, c.resolved_at "
                + "FROM complaints c "
                + "INNER JOIN students s ON c.student_id = s.student_id "
                + "LEFT JOIN rooms r ON c.room_id = r.room_id "
                + "ORDER BY c.created_at DESC, c.complaint_id DESC";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                complaints.add(mapRow(rs, true));
            }
        }
        return complaints;
    }

    public boolean updateComplaintStatus(int complaintId, String newStatus) throws SQLException {
        boolean resolved = "RESOLVED".equalsIgnoreCase(newStatus);
        String sql = resolved
                ? "UPDATE complaints SET status = ?, resolved_at = CURRENT_TIMESTAMP WHERE complaint_id = ?"
                : "UPDATE complaints SET status = ?, resolved_at = NULL WHERE complaint_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, newStatus.toUpperCase());
            ps.setInt(2, complaintId);
            return ps.executeUpdate() > 0;
        }
    }

    public boolean deleteComplaint(int complaintId) throws SQLException {
        String sql = "DELETE FROM complaints WHERE complaint_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, complaintId);
            return ps.executeUpdate() > 0;
        }
    }

    private ComplaintView mapRow(ResultSet rs, boolean includeResolvedAt) throws SQLException {
        int rawRoomId = rs.getInt("room_id");
        Integer roomId = rs.wasNull() ? null : rawRoomId;
        Timestamp createdTs = rs.getTimestamp("created_at");
        Timestamp resolvedTs = includeResolvedAt ? rs.getTimestamp("resolved_at") : null;
        return new ComplaintView(
                rs.getInt("complaint_id"),
                rs.getInt("student_id"),
                rs.getString("student_name"),
                roomId,
                rs.getString("room_number"),
                rs.getString("category"),
                rs.getString("priority"),
                rs.getString("description"),
                rs.getString("status"),
                createdTs != null ? createdTs.toLocalDateTime() : null,
                resolvedTs != null ? resolvedTs.toLocalDateTime() : null
        );
    }
}
