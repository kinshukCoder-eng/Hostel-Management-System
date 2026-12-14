# Hostel Management System (Java + MySQL)

Course Project for **Programming in Java (25CSE0202)**

## 1. Problem Statement
University hostels and PGs often rely on scattered spreadsheets or paper registers to track room vacancies, student allotments, monthly rent dues, and maintenance complaints. This leads to double-booked beds, missed rent follow-ups, and unresolved repair requests. This system provides a structured Java + MySQL application for hostel wardens to manage rooms, students, and allotments reliably.

## 2. Project Objectives & Scope
### v1 (Current Prototype)
- Add and view hostel rooms with live vacancy tracking.
- Register students and allot them to available rooms using JDBC transactions.
- Enforce capacity limits with database `CHECK` constraints and custom Java exceptions (`RoomFullException`, `StudentNotFoundException`).

### v2 (Planned)
- Room transfers and student check-outs.
- Fee & rent tracking with monthly CSV report exports.
- Maintenance complaint logging and status updates.
- SQL triggers for bed counts and SQL views for pending dues.

## 3. Setup Instructions
1. Ensure you have **JDK 17+** and **MySQL 8+** installed.
2. Run `sql/schema.sql` in MySQL Workbench or the MySQL CLI to create `hostel_db`, the tables, and sample data.
3. Update `USER` and `PASSWORD` in `src/com/hostel/config/DBConnection.java`.
4. Download the **MySQL Connector/J** JAR file and add it to your project's classpath/libraries.
5. Run `src/com/hostel/main/MainApp.java`.
