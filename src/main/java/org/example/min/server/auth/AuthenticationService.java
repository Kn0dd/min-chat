package org.example.min.server.auth;

import org.example.min.common.protocol.ErrorCode;
import org.example.min.server.exception.AuthenticationException;
import org.example.min.server.exception.StorageException;
import org.example.min.server.repository.UserRepository;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

public final class AuthenticationService {
    private static final int MIN_USERNAME_LENGTH = 3;
    private static final int MAX_USERNAME_LENGTH = 32;
    private static final int MAX_BCRYPT_PASSWORD_BYTES = 72;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public AuthenticationService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public AuthenticationResult register(String username, String password)
            throws AuthenticationException, StorageException {
        String normalizedUsername = normalizeUsername(username);
        validateCredentials(normalizedUsername, password);

        String passwordHash = passwordEncoder.encode(password);
        if (!userRepository.createUser(normalizedUsername, passwordHash)) {
            throw new AuthenticationException(ErrorCode.USERNAME_TAKEN, "That username is already registered");
        }
        return AuthenticationResult.success(normalizedUsername, "Registration successful");
    }

    public AuthenticationResult login(String username, String password)
            throws AuthenticationException, StorageException {
        String normalizedUsername = normalizeUsername(username);
        try {
            validateCredentials(normalizedUsername, password);
        } catch (AuthenticationException exception) {
            throw new AuthenticationException(ErrorCode.INVALID_CREDENTIALS, "Invalid username or password");
        }

        Optional<String> passwordHash = userRepository.findPasswordHash(normalizedUsername);
        if (passwordHash.isEmpty() || !passwordEncoder.matches(password, passwordHash.get())) {
            throw new AuthenticationException(ErrorCode.INVALID_CREDENTIALS, "Invalid username or password");
        }
        return AuthenticationResult.success(normalizedUsername, "Login successful");
    }

    private static void validateCredentials(String username, String password) throws AuthenticationException {
        if (username == null || username.length() < MIN_USERNAME_LENGTH || username.length() > MAX_USERNAME_LENGTH) {
            throw new AuthenticationException(ErrorCode.INVALID_REQUEST,
                    "Username must contain between 3 and 32 characters");
        }
        if (password == null || password.isBlank()) {
            throw new AuthenticationException(ErrorCode.INVALID_REQUEST, "Password must not be empty");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BCRYPT_PASSWORD_BYTES) {
            throw new AuthenticationException(ErrorCode.INVALID_REQUEST, "Password is too long");
        }
    }

    private static String normalizeUsername(String username) {
        return username == null ? null : username.trim();
    }
}