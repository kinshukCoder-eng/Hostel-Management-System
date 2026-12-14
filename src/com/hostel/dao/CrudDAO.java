package com.hostel.dao;

import java.sql.SQLException;
import java.util.List;

public interface CrudDAO<T> {
    void add(T item) throws SQLException;
    List<T> getAll() throws SQLException;
    T getById(int id) throws SQLException;
    boolean update(T item) throws SQLException;
    boolean delete(int id) throws SQLException;
}
