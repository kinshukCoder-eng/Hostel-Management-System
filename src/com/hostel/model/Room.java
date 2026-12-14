package com.hostel.model;

public class Room {
    private int roomId;
    private String roomNumber;
    private String roomType;
    private int capacity;
    private int occupiedBeds;
    private double monthlyRent;
    private String occupants = "None";

    public Room(String roomNumber, String roomType, int capacity, double monthlyRent) {
        this.roomNumber = roomNumber;
        this.roomType = roomType;
        this.capacity = capacity;
        this.occupiedBeds = 0;
        this.monthlyRent = monthlyRent;
    }

    public Room(int roomId, String roomNumber, String roomType, int capacity, int occupiedBeds, double monthlyRent) {
        this.roomId = roomId;
        this.roomNumber = roomNumber;
        this.roomType = roomType;
        this.capacity = capacity;
        this.occupiedBeds = occupiedBeds;
        this.monthlyRent = monthlyRent;
    }

    public int getRoomId() { return roomId; }
    public String getRoomNumber() { return roomNumber; }
    public String getRoomType() { return roomType; }
    public int getCapacity() { return capacity; }
    public int getOccupiedBeds() { return occupiedBeds; }
    public double getMonthlyRent() { return monthlyRent; }
    public String getOccupants() { return (occupants == null || occupants.isBlank()) ? "None" : occupants; }
    public void setOccupants(String occupants) {
        this.occupants = (occupants == null || occupants.isBlank()) ? "None" : occupants;
    }

    public boolean hasVacancy() {
        return occupiedBeds < capacity;
    }

    @Override
    public String toString() {
        return String.format("ID: %d | Room: %s (%s) | Beds: %d/%d | Rent: ₹%.2f",
                roomId, roomNumber, roomType, occupiedBeds, capacity, monthlyRent);
    }
}
