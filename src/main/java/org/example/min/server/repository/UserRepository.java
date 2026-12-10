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

    public boolean loginExists(String login) throws StorageException {
        return exists("SELECT 1 FROM users WHERE login = ? COLLATE NOCASE", login);
    }

    public boolean nicknameExists(String nickname) throws StorageException {
        return exists("SELECT 1 FROM users WHERE nickname = ? COLLATE NOCASE", nickname);
    }

    public void updatePasswordHash(String login, String passwordHash) throws StorageException {
        String sql = "UPDATE users SET password_hash = ? WHERE login = ? COLLATE NOCASE";
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, passwordHash);
            statement.setString(2, login);
            if (statement.executeUpdate() != 1) {
                throw new StorageException("Could not update the administrator password", null);
            }
        } catch (SQLException exception) {
            throw new StorageException("Could not update the administrator password", exception);
        }
    }

    public void updateNickname(String login, String nickname) throws StorageException {
        String sql = "UPDATE users SET nickname = ? WHERE login = ? COLLATE NOCASE";
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, nickname);
            statement.setString(2, login);
            if (statement.executeUpdate() != 1) {
                throw new StorageException("Could not update the administrator nickname", null);
            }
        } catch (SQLException exception) {
            throw new StorageException("Could not update the administrator nickname", exception);
        }
    }

    public void updateProfile(String login, String nickname, String avatar) throws StorageException {
        String sql = "UPDATE users SET nickname = ?, avatar = ? WHERE login = ? COLLATE NOCASE";
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, nickname);
            statement.setString(2, avatar);
            statement.setString(3, login);
            if (statement.executeUpdate() != 1) {
                throw new StorageException("Could not update the user profile", null);
            }
        } catch (SQLException exception) {
            throw new StorageException("Could not update the user profile", exception);
        }
    }

    public boolean createUser(String login, String nickname, String passwordHash) throws StorageException {
        return createUser(login, nickname, passwordHash, null);
    }

    public boolean createUser(String login, String nickname, String passwordHash, String avatar) throws StorageException {
        String sql = "INSERT INTO users (login, nickname, password_hash, avatar) VALUES (?, ?, ?, ?)";
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, login);
            statement.setString(2, nickname);
            statement.setString(3, passwordHash);
            statement.setString(4, avatar);
            return statement.executeUpdate() == 1;
        } catch (SQLException exception) {
            throw new StorageException("Could not save user account", exception);
        }
    }

    public Optional<StoredUser> findByLogin(String login) throws StorageException {
        String sql = "SELECT login, nickname, password_hash, avatar FROM users WHERE login = ? COLLATE NOCASE";
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, login);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return Optional.empty();
                }
                return Optional.of(new StoredUser(
                        resultSet.getString("login"),
                        resultSet.getString("nickname"),
                        resultSet.getString("password_hash"),
                        resultSet.getString("avatar")));
            }
        } catch (SQLException exception) {
            throw new StorageException("Could not read user account", exception);
        }
    }

    private boolean exists(String sql, String value) throws StorageException {
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, value);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next();
            }
        } catch (SQLException exception) {
            throw new StorageException("Could not read user account", exception);
        }
    }

    private void initializeSchema() throws SQLException {
        try (Connection connection = openConnection(); Statement statement = connection.createStatement()) {
            if (tableExists(connection, "users") && hasColumn(connection, "username") && !hasColumn(connection, "login")) {
                statement.execute("""
                        CREATE TABLE users_new (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        login TEXT NOT NULL COLLATE NOCASE UNIQUE,
                        nickname TEXT NOT NULL COLLATE NOCASE UNIQUE,
                        password_hash TEXT NOT NULL,
                        avatar TEXT,
                        created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP)
                        """);
                statement.execute("""
                        INSERT INTO users_new (login, nickname, password_hash, created_at)
                        SELECT username, username, password_hash, created_at FROM users
                        """);
                statement.execute("DROP TABLE users");
                statement.execute("ALTER TABLE users_new RENAME TO users");
                return;
            }
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS users (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    login TEXT NOT NULL COLLATE NOCASE UNIQUE,
                    nickname TEXT NOT NULL COLLATE NOCASE UNIQUE,
                    password_hash TEXT NOT NULL,
                    avatar TEXT,
                    created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP)
                    """);
            if (!hasColumn(connection, "avatar")) {
                statement.execute("ALTER TABLE users ADD COLUMN avatar TEXT");
            }
        }
    }

    private static boolean tableExists(Connection connection, String table) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery(
                     "SELECT name FROM sqlite_master WHERE type = 'table' AND name = '" + table + "'")) {
            return resultSet.next();
        }
    }

    private static boolean hasColumn(Connection connection, String column) throws SQLException {
        try (ResultSet resultSet = connection.getMetaData().getColumns(null, null, "users", column)) {
            if (resultSet.next()) {
                return true;
            }
        }
        try (Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery("PRAGMA table_info(users)")) {
            while (resultSet.next()) {
                if (column.equalsIgnoreCase(resultSet.getString("name"))) {
                    return true;
                }
            }
        }
        return false;
    }

    private Connection openConnection() throws SQLException {
        return DriverManager.getConnection(jdbcUrl);
    }

    public record StoredUser(String login, String nickname, String passwordHash, String avatar) {
    }
}
