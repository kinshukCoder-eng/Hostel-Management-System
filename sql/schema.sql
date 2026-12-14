CREATE DATABASE IF NOT EXISTS hostel_db;
USE hostel_db;

CREATE TABLE rooms (
    room_id INT AUTO_INCREMENT PRIMARY KEY,
    room_number VARCHAR(10) NOT NULL UNIQUE,
    room_type ENUM('SINGLE', 'DOUBLE', 'TRIPLE') NOT NULL,
    capacity INT NOT NULL,
    occupied_beds INT NOT NULL DEFAULT 0,
    monthly_rent DECIMAL(10, 2) NOT NULL,
    CHECK (occupied_beds <= capacity),
    CHECK (occupied_beds >= 0)
);

CREATE TABLE students (
    student_id INT AUTO_INCREMENT PRIMARY KEY,
    full_name VARCHAR(100) NOT NULL,
    phone VARCHAR(15) NOT NULL UNIQUE,
    email VARCHAR(100),
    guardian_phone VARCHAR(15) NOT NULL,
    join_date DATE NOT NULL,
    status ENUM('ACTIVE', 'LEFT') NOT NULL DEFAULT 'ACTIVE'
);

CREATE TABLE allotments (
    allotment_id INT AUTO_INCREMENT PRIMARY KEY,
    student_id INT NOT NULL,
    room_id INT NOT NULL,
    allotted_date DATE NOT NULL,
    vacated_date DATE DEFAULT NULL,
    FOREIGN KEY (student_id) REFERENCES students(student_id),
    FOREIGN KEY (room_id) REFERENCES rooms(room_id)
);

-- Sample data to test immediately
INSERT INTO rooms (room_number, room_type, capacity, occupied_beds, monthly_rent) VALUES
('A-101', 'SINGLE', 1, 0, 8500.00),
('A-102', 'DOUBLE', 2, 0, 6000.00),
('B-201', 'TRIPLE', 3, 0, 4500.00);
