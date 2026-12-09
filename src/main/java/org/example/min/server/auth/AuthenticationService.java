package org.example.min.server.auth;

import org.example.min.common.protocol.ErrorCode;
import org.example.min.server.exception.AuthenticationException;
import org.example.min.server.exception.StorageException;
import org.example.min.server.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

public final class AuthenticationService {
    public static final String ADMINISTRATOR_LOGIN = "Admin";
    public static final String ADMINISTRATOR_NICKNAME = "Admin";
    private static final String ADMINISTRATOR_PASSWORD = "3553";
    private static final Logger LOGGER = LoggerFactory.getLogger(AuthenticationService.class);
    private static final int MIN_NAME_LENGTH = 3;
    private static final int MAX_NAME_LENGTH = 32;
    private static final int MAX_BCRYPT_PASSWORD_BYTES = 72;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public AuthenticationService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public void ensureAdministrator() throws StorageException {
        String passwordHash = passwordEncoder.encode(ADMINISTRATOR_PASSWORD);
        Optional<UserRepository.StoredUser> existing = userRepository.findByLogin(ADMINISTRATOR_LOGIN);
        if (existing.isPresent()) {
            userRepository.updatePasswordHash(ADMINISTRATOR_LOGIN, passwordHash);
            if (!ADMINISTRATOR_NICKNAME.equalsIgnoreCase(existing.get().nickname())
                    && !userRepository.nicknameExists(ADMINISTRATOR_NICKNAME)) {
                userRepository.updateNickname(ADMINISTRATOR_LOGIN, ADMINISTRATOR_NICKNAME);
            }
            return;
        }
        if (userRepository.nicknameExists(ADMINISTRATOR_NICKNAME)) {
            LOGGER.warn("Administrator account was not created because the nickname Admin is already taken");
            return;
        }
        if (!userRepository.createUser(ADMINISTRATOR_LOGIN, ADMINISTRATOR_NICKNAME, passwordHash)) {
            throw new StorageException("Could not create the administrator account", null);
        }
    }

    public AuthenticationResult register(String login, String password, String nickname)
            throws AuthenticationException, StorageException {
        String normalizedLogin = normalize(login);
        String normalizedNickname = normalize(nickname);
        validateName(normalizedLogin, "Login");
        validateName(normalizedNickname, "Nickname");
        validatePassword(password);

        if (userRepository.loginExists(normalizedLogin)) {
            throw new AuthenticationException(ErrorCode.USERNAME_TAKEN, "That login is already registered");
        }
        if (userRepository.nicknameExists(normalizedNickname)) {
            throw new AuthenticationException(ErrorCode.NICKNAME_TAKEN, "That nickname is already taken");
        }

        String passwordHash = passwordEncoder.encode(password);
        if (!userRepository.createUser(normalizedLogin, normalizedNickname, passwordHash)) {
            throw new AuthenticationException(ErrorCode.SERVER_ERROR, "Could not create the account");
        }
        return AuthenticationResult.success(normalizedLogin, normalizedNickname, "Registration successful");
    }

    public AuthenticationResult login(String login, String password)
            throws AuthenticationException, StorageException {
        String normalizedLogin = normalize(login);
        try {
            validateName(normalizedLogin, "Login");
            validatePassword(password);
        } catch (AuthenticationException exception) {
            throw new AuthenticationException(ErrorCode.INVALID_CREDENTIALS, "Invalid login or password");
        }

        Optional<UserRepository.StoredUser> storedUser = userRepository.findByLogin(normalizedLogin);
        if (storedUser.isEmpty() || !passwordEncoder.matches(password, storedUser.get().passwordHash())) {
            throw new AuthenticationException(ErrorCode.INVALID_CREDENTIALS, "Invalid login or password");
        }
        UserRepository.StoredUser user = storedUser.get();
        return AuthenticationResult.success(user.login(), user.nickname(), "Login successful");
    }

    private static void validateName(String value, String fieldName) throws AuthenticationException {
        if (value == null || value.length() < MIN_NAME_LENGTH || value.length() > MAX_NAME_LENGTH) {
            throw new AuthenticationException(ErrorCode.INVALID_REQUEST,
                    fieldName + " must contain between 3 and 32 characters");
        }
    }

    private static void validatePassword(String password) throws AuthenticationException {
        if (password == null || password.isBlank()) {
            throw new AuthenticationException(ErrorCode.INVALID_REQUEST, "Password must not be empty");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BCRYPT_PASSWORD_BYTES) {
            throw new AuthenticationException(ErrorCode.INVALID_REQUEST, "Password is too long");
        }
    }

    private static String normalize(String value) {
        return value == null ? null : value.trim();
    }
}
