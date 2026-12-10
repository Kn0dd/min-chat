package org.example.min.server.repository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserRepositoryTest {
    @TempDir
    Path tempDirectory;

    @Test
    void savesAndLoadsAvatar() throws Exception {
        UserRepository repository = new UserRepository(tempDirectory.resolve("users.db"));

        assertTrue(repository.createUser("login", "nickname", "password-hash", "encoded-avatar"));

        UserRepository.StoredUser storedUser = repository.findByLogin("login").orElseThrow();
        assertEquals("encoded-avatar", storedUser.avatar());
    }

    @Test
    void addsAvatarColumnToExistingDatabase() throws Exception {
        Path databasePath = tempDirectory.resolve("legacy-users.db");
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + databasePath);
             Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE users (id INTEGER PRIMARY KEY AUTOINCREMENT, "
                    + "login TEXT NOT NULL UNIQUE, nickname TEXT NOT NULL UNIQUE, "
                    + "password_hash TEXT NOT NULL, created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP)");
            statement.execute("INSERT INTO users (login, nickname, password_hash) "
                    + "VALUES ('legacy-login', 'legacy-nickname', 'password-hash')");
        }

        UserRepository repository = new UserRepository(databasePath);

        UserRepository.StoredUser storedUser = repository.findByLogin("legacy-login").orElseThrow();
        assertNull(storedUser.avatar());
        assertEquals("legacy-nickname", storedUser.nickname());
    }
}