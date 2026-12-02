package org.example.min.server.repository;

import org.example.min.server.exception.StorageException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Optional;

public final class UserRepository {
    private final String jdbcUrl;

    public UserRepository(Path databasePath) throws StorageException {
        Path absolutePath = databasePath.toAbsolutePath();
        jdbcUrl = "jdbc:sqlite:" + absolutePath;
        try {
            Path parent = absolutePath.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            initializeSchema();
        } catch (IOException | SQLException exception) {
            throw new StorageException("Could not initialize user storage", exception);
        }
    }

    public boolean createUser(String username, String passwordHash) throws StorageException {
        String sql = "INSERT OR IGNORE INTO users (username, password_hash) VALUES (?, ?)";
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, username);
            statement.setString(2, passwordHash);
            return statement.executeUpdate() == 1;
        } catch (SQLException exception) {
            throw new StorageException("Could not save user account", exception);
        }
    }

    public Optional<String> findPasswordHash(String username) throws StorageException {
        String sql = "SELECT password_hash FROM users WHERE username = ?";
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, username);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? Optional.of(resultSet.getString("password_hash")) : Optional.empty();
            }
        } catch (SQLException exception) {
            throw new StorageException("Could not read user account", exception);
        }
    }

    private void initializeSchema() throws SQLException {
        String sql = "CREATE TABLE IF NOT EXISTS users ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "username TEXT NOT NULL COLLATE NOCASE UNIQUE, "
                + "password_hash TEXT NOT NULL, "
                + "created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP)";
        try (Connection connection = openConnection(); Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private Connection openConnection() throws SQLException {
        return DriverManager.getConnection(jdbcUrl);
    }
}