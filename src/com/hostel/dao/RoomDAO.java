package com.hostel.dao;

import com.hostel.config.DBConnection;
import com.hostel.model.Room;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class RoomDAO implements CrudDAO<Room> {

    @Override
    public void add(Room room) throws SQLException {
        String sql = "INSERT INTO rooms (room_number, room_type, capacity, occupied_beds, monthly_rent) VALUES (?, ?, ?, ?, ?)";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, room.getRoomNumber());
            ps.setString(2, room.getRoomType());
            ps.setInt(3, room.getCapacity());
            ps.setInt(4, room.getOccupiedBeds());
            ps.setDouble(5, room.getMonthlyRent());
            ps.executeUpdate();
        }
    }

    @Override
    public List<Room> getAll() throws SQLException {
        return fetchRooms(false);
    }

    public List<Room> getAvailableRooms() throws SQLException {
        return fetchRooms(true);
    }

    private List<Room> fetchRooms(boolean availableOnly) throws SQLException {
        List<Room> rooms = new ArrayList<>();
        String sql = "SELECT r.*, GROUP_CONCAT(s.full_name ORDER BY s.full_name SEPARATOR ', ') AS occupants " +
                     "FROM rooms r " +
                     "LEFT JOIN allotments a ON r.room_id = a.room_id AND a.vacated_date IS NULL " +
                     "LEFT JOIN students s ON a.student_id = s.student_id " +
                     (availableOnly ? "WHERE r.occupied_beds < r.capacity " : "") +
                     "GROUP BY r.room_id " +
                     "ORDER BY r.room_id ASC";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                rooms.add(mapRow(rs, true));
            }
        }
        return rooms;
    }

    @Override
    public Room getById(int id) throws SQLException {
        String sql = "SELECT * FROM rooms WHERE room_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return mapRow(rs, false);
            }
        }
        return null;
    }

    private Room mapRow(ResultSet rs, boolean includeOccupants) throws SQLException {
        Room room = new Room(
                rs.getInt("room_id"),
                rs.getString("room_number"),
                rs.getString("room_type"),
                rs.getInt("capacity"),
                rs.getInt("occupied_beds"),
                rs.getDouble("monthly_rent")
        );
        if (includeOccupants) {
            room.setOccupants(rs.getString("occupants"));
        }
        return room;
    }
}
