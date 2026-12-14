USE hostel_db;

-- ============================================================================
-- Hostel Management System v2 Upgrade Script
-- Adds fee_payments & complaints tables, bed-sync triggers, and summary views.
-- Safe to run on an existing v1 database without losing existing data.
-- ============================================================================

CREATE TABLE IF NOT EXISTS fee_payments (
    payment_id INT AUTO_INCREMENT PRIMARY KEY,
    student_id INT NOT NULL,
    billing_month CHAR(7) NOT NULL,
    amount_paid DECIMAL(10, 2) NOT NULL,
    payment_date DATE NOT NULL,
    payment_mode ENUM('CASH', 'UPI', 'CARD', 'BANK_TRANSFER') NOT NULL,
    remarks VARCHAR(255) DEFAULT NULL,
    FOREIGN KEY (student_id) REFERENCES students(student_id),
    CHECK (amount_paid > 0)
);

CREATE TABLE IF NOT EXISTS complaints (
    complaint_id INT AUTO_INCREMENT PRIMARY KEY,
    student_id INT NOT NULL,
    room_id INT DEFAULT NULL,
    category ENUM('ELECTRICAL', 'PLUMBING', 'FURNITURE', 'CLEANING', 'INTERNET', 'OTHER') NOT NULL,
    priority ENUM('HIGH', 'MEDIUM', 'LOW') NOT NULL,
    description VARCHAR(255) NOT NULL,
    status ENUM('OPEN', 'IN_PROGRESS', 'RESOLVED') NOT NULL DEFAULT 'OPEN',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    resolved_at TIMESTAMP NULL DEFAULT NULL,
    FOREIGN KEY (student_id) REFERENCES students(student_id),
    FOREIGN KEY (room_id) REFERENCES rooms(room_id)
);

DROP TRIGGER IF EXISTS trg_allotments_after_insert;
DROP TRIGGER IF EXISTS trg_allotments_after_update;
DROP TRIGGER IF EXISTS trg_allotments_after_delete;

DELIMITER //

CREATE TRIGGER trg_allotments_after_insert
AFTER INSERT ON allotments
FOR EACH ROW
BEGIN
    IF NEW.vacated_date IS NULL THEN
        UPDATE rooms SET occupied_beds = occupied_beds + 1 WHERE room_id = NEW.room_id;
    END IF;
END//

CREATE TRIGGER trg_allotments_after_update
AFTER UPDATE ON allotments
FOR EACH ROW
BEGIN
    IF OLD.vacated_date IS NULL AND NEW.vacated_date IS NOT NULL THEN
        UPDATE rooms SET occupied_beds = GREATEST(0, occupied_beds - 1) WHERE room_id = OLD.room_id;
    ELSEIF OLD.vacated_date IS NOT NULL AND NEW.vacated_date IS NULL THEN
        UPDATE rooms SET occupied_beds = occupied_beds + 1 WHERE room_id = NEW.room_id;
    ELSEIF OLD.vacated_date IS NULL AND NEW.vacated_date IS NULL AND OLD.room_id <> NEW.room_id THEN
        UPDATE rooms SET occupied_beds = GREATEST(0, occupied_beds - 1) WHERE room_id = OLD.room_id;
        UPDATE rooms SET occupied_beds = occupied_beds + 1 WHERE room_id = NEW.room_id;
    END IF;
END//

CREATE TRIGGER trg_allotments_after_delete
AFTER DELETE ON allotments
FOR EACH ROW
BEGIN
    IF OLD.vacated_date IS NULL THEN
        UPDATE rooms SET occupied_beds = GREATEST(0, occupied_beds - 1) WHERE room_id = OLD.room_id;
    END IF;
END//

DELIMITER ;

CREATE OR REPLACE VIEW v_room_occupancy_summary AS
SELECT
    r.room_id,
    r.room_number,
    r.room_type,
    r.capacity,
    r.occupied_beds,
    (r.capacity - r.occupied_beds) AS vacant_beds,
    r.monthly_rent,
    COALESCE(GROUP_CONCAT(s.full_name ORDER BY s.full_name SEPARATOR ', '), 'None') AS occupants,
    CASE WHEN r.occupied_beds < r.capacity THEN 'AVAILABLE' ELSE 'FULL' END AS availability_status
FROM rooms r
LEFT JOIN allotments a ON r.room_id = a.room_id AND a.vacated_date IS NULL
LEFT JOIN students s ON a.student_id = s.student_id
GROUP BY r.room_id, r.room_number, r.room_type, r.capacity, r.occupied_beds, r.monthly_rent;

CREATE OR REPLACE VIEW v_pending_dues AS
SELECT
    s.student_id,
    s.full_name,
    s.phone,
    r.room_id,
    r.room_number,
    DATE_FORMAT(CURDATE(), '%Y-%m') AS billing_month,
    r.monthly_rent,
    COALESCE(SUM(fp.amount_paid), 0.00) AS total_paid,
    GREATEST(r.monthly_rent - COALESCE(SUM(fp.amount_paid), 0.00), 0.00) AS pending_amount,
    CASE
        WHEN COALESCE(SUM(fp.amount_paid), 0.00) >= r.monthly_rent THEN 'PAID'
        WHEN COALESCE(SUM(fp.amount_paid), 0.00) > 0 THEN 'PARTIAL'
        ELSE 'UNPAID'
    END AS payment_status
FROM allotments a
INNER JOIN students s ON a.student_id = s.student_id
INNER JOIN rooms r ON a.room_id = r.room_id
LEFT JOIN fee_payments fp
    ON fp.student_id = s.student_id
   AND fp.billing_month = DATE_FORMAT(CURDATE(), '%Y-%m')
WHERE a.vacated_date IS NULL
  AND s.status = 'ACTIVE'
GROUP BY s.student_id, s.full_name, s.phone, r.room_id, r.room_number, r.monthly_rent;

CREATE OR REPLACE VIEW v_open_complaints AS
SELECT
    c.complaint_id,
    c.student_id,
    s.full_name AS student_name,
    c.room_id,
    COALESCE(r.room_number, 'Common Area') AS room_number,
    c.category,
    c.priority,
    c.description,
    c.status,
    c.created_at
FROM complaints c
INNER JOIN students s ON c.student_id = s.student_id
LEFT JOIN rooms r ON c.room_id = r.room_id
WHERE c.status IN ('OPEN', 'IN_PROGRESS');
