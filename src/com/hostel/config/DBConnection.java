package com.hostel.config;

import java.io.FileInputStream;
import java.io.IOException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

public class DBConnection {
    private static final String CONFIG_FILE = "db.properties";

    public static Connection getConnection() throws SQLException {
        Properties props = loadProperties();
        String url = props.getProperty("db.url");
        String user = props.getProperty("db.user");
        String password = props.getProperty("db.password");

        if (url == null || url.isBlank() || user == null || user.isBlank() || password == null) {
            throw new SQLException(
                    "Invalid " + CONFIG_FILE + ": required keys db.url, db.user, and db.password must be set.");
        }
        return DriverManager.getConnection(url.trim(), user.trim(), password);
    }

    private static Properties loadProperties() throws SQLException {
        Properties props = new Properties();
        try (FileInputStream fis = new FileInputStream(CONFIG_FILE)) {
            props.load(fis);
        } catch (IOException e) {
            throw new SQLException(
                    "Unable to load database configuration from " + CONFIG_FILE
                            + ". Copy db.properties.example to db.properties and set your credentials.",
                    e);
        }
        return props;
    }
}
