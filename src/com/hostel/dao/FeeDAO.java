package com.hostel.dao;

import com.hostel.config.DBConnection;
import com.hostel.model.FeePayment;
import com.hostel.model.PendingDueView;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

public class FeeDAO {

    public void recordPayment(FeePayment payment) throws SQLException {
        String sql = "INSERT INTO fee_payments (student_id, billing_month, amount_paid, payment_date, payment_mode, remarks) "
                + "VALUES (?, ?, ?, ?, ?, ?)";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, payment.studentId());
            ps.setString(2, payment.billingMonth());
            ps.setDouble(3, payment.amountPaid());
            ps.setDate(4, Date.valueOf(payment.paymentDate()));
            ps.setString(5, payment.paymentMode());
            if (payment.remarks() == null || payment.remarks().isBlank()) {
                ps.setNull(6, Types.VARCHAR);
            } else {
                ps.setString(6, payment.remarks().trim());
            }
            ps.executeUpdate();
        }
    }

    public List<PendingDueView> getCurrentMonthPendingDues() throws SQLException {
        List<PendingDueView> dues = new ArrayList<>();
        String sql = "SELECT student_id, full_name, phone, room_id, room_number, billing_month, "
                + "monthly_rent, total_paid, pending_amount, payment_status "
                + "FROM v_pending_dues";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                dues.add(new PendingDueView(
                        rs.getInt("student_id"),
                        rs.getString("full_name"),
                        rs.getString("phone"),
                        rs.getInt("room_id"),
                        rs.getString("room_number"),
                        rs.getString("billing_month"),
                        rs.getDouble("monthly_rent"),
                        rs.getDouble("total_paid"),
                        rs.getDouble("pending_amount"),
                        rs.getString("payment_status")
                ));
            }
        }
        return dues;
    }

    public List<FeePayment> getPaymentHistory(Integer studentIdFilter) throws SQLException {
        List<FeePayment> payments = new ArrayList<>();
        String sql = "SELECT fp.payment_id, fp.student_id, s.full_name, fp.billing_month, "
                + "fp.amount_paid, fp.payment_date, fp.payment_mode, fp.remarks "
                + "FROM fee_payments fp "
                + "INNER JOIN students s ON fp.student_id = s.student_id "
                + (studentIdFilter != null ? "WHERE fp.student_id = ? " : "")
                + "ORDER BY fp.payment_date DESC, fp.payment_id DESC";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            if (studentIdFilter != null) {
                ps.setInt(1, studentIdFilter);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Date paymentDate = rs.getDate("payment_date");
                    payments.add(new FeePayment(
                            rs.getInt("payment_id"),
                            rs.getInt("student_id"),
                            rs.getString("full_name"),
                            rs.getString("billing_month"),
                            rs.getDouble("amount_paid"),
                            paymentDate != null ? paymentDate.toLocalDate() : null,
                            rs.getString("payment_mode"),
                            rs.getString("remarks")
                    ));
                }
            }
        }
        return payments;
    }

    public boolean deletePayment(int paymentId) throws SQLException {
        String sql = "DELETE FROM fee_payments WHERE payment_id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, paymentId);
            return ps.executeUpdate() > 0;
        }
    }
}
