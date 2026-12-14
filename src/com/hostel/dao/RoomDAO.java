package com.hostel.dao;

import com.hostel.config.DBConnection;
import com.hostel.model.Room;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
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
        return fetchFromSummaryView(false);
    }

    public List<Room> getAvailableRooms() throws SQLException {
        return fetchFromSummaryView(true);
    }

    private List<Room> fetchFromSummaryView(boolean availableOnly) throws SQLException {
        List<Room> rooms = new ArrayList<>();
        String sql = "SELECT room_id, room_number, room_type, capacity, occupied_beds, monthly_rent, occupants "
                + "FROM v_room_occupancy_summary "
                + (availableOnly ? "WHERE availability_status = 'AVAILABLE' " : "")
                + "ORDER BY room_id ASC";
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
                if (rs.next()) {
                    return mapRow(rs, false);
                }
            }
        }
        return null;
    }

    @Override
    public boolean update(Room room) throws SQLException {
        String sql = "UPDATE rooms SET room_number = ?, room_type = ?, capacity = ?, monthly_rent = ? WHERE room_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, room.getRoomNumber());
            ps.setString(2, room.getRoomType());
            ps.setInt(3, room.getCapacity());
            ps.setDouble(4, room.getMonthlyRent());
            ps.setInt(5, room.getRoomId());
            return ps.executeUpdate() > 0;
        }
    }

    @Override
    public boolean delete(int id) throws SQLException {
        String sql = "DELETE FROM rooms WHERE room_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            return ps.executeUpdate() > 0;
        }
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
