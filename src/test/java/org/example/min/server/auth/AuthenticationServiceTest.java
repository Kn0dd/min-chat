package org.example.min.server.auth;

import org.example.min.common.protocol.ErrorCode;
import org.example.min.server.exception.AuthenticationException;
import org.example.min.server.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Path;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AuthenticationServiceTest {
    @TempDir
    Path tempDirectory;

    @Test
    void preservesAvatarAcrossRegistrationAndLogin() throws Exception {
        AuthenticationService service = new AuthenticationService(
                new UserRepository(tempDirectory.resolve("users.db")));
        String avatar = encodedPng();

        AuthenticationResult registration = service.register("test-login", "Secure-pass1", "Test User", avatar);
        AuthenticationResult login = service.login("test-login", "Secure-pass1");

        assertEquals(avatar, registration.avatar());
        assertEquals(avatar, login.avatar());
    }

    @Test
    void rejectsInvalidAvatarDuringRegistration() throws Exception {
        AuthenticationService service = new AuthenticationService(
                new UserRepository(tempDirectory.resolve("users.db")));

        AuthenticationException exception = assertThrows(AuthenticationException.class,
                () -> service.register("test-login", "Secure-pass1", "Test User", "not-an-image"));

        assertEquals(ErrorCode.INVALID_REQUEST, exception.errorCode());
    }

    @Test
    void updatesNicknameAndAvatar() throws Exception {
        AuthenticationService service = new AuthenticationService(
                new UserRepository(tempDirectory.resolve("users.db")));
        service.register("test-login", "Secure-pass1", "Old Nick", encodedPng());

        AuthenticationResult updated = service.updateProfile("test-login", "New Nick", null);
        AuthenticationResult login = service.login("test-login", "Secure-pass1");

        assertEquals("New Nick", updated.nickname());
        assertNull(updated.avatar());
        assertEquals("New Nick", login.nickname());
        assertNull(login.avatar());
    }

    @Test
    void rejectsNicknameAlreadyUsedByAnotherAccount() throws Exception {
        AuthenticationService service = new AuthenticationService(
                new UserRepository(tempDirectory.resolve("users.db")));
        service.register("first-login", "Secure-pass1", "First Nick", null);
        service.register("second-login", "Secure-pass1", "Second Nick", null);

        AuthenticationException exception = assertThrows(AuthenticationException.class,
                () -> service.updateProfile("second-login", "First Nick", null));

        assertEquals(ErrorCode.NICKNAME_TAKEN, exception.errorCode());
    }

    @Test
    void requiresTheOldPasswordAndStoresTheNewPassword() throws Exception {
        AuthenticationService service = new AuthenticationService(
                new UserRepository(tempDirectory.resolve("users.db")));
        service.register("test-login", "Old-pass1", "Test User", null);

        AuthenticationException exception = assertThrows(AuthenticationException.class,
                () -> service.changePassword("test-login", "wrong-password", "New-pass1"));
        assertEquals(ErrorCode.INVALID_CREDENTIALS, exception.errorCode());

        service.changePassword("test-login", "Old-pass1", "New-pass1");

        assertThrows(AuthenticationException.class, () -> service.login("test-login", "Old-pass1"));
        assertEquals("test-login", service.login("test-login", "New-pass1").login());
    }

    @Test
    void requiresStrongPasswordsForRegistrationAndPasswordChanges() throws Exception {
        AuthenticationService service = new AuthenticationService(
                new UserRepository(tempDirectory.resolve("users.db")));
        service.register("test-login", "Secure-pass1", "Test User", null);
        assertEquals("eight-char", service.register("eight-char", "Abcdefg1", "Eight Char", null).login());

        for (String password : new String[]{"shortA1", "alllowercase1", "ALLUPPERCASE1"}) {
            AuthenticationException registrationException = assertThrows(AuthenticationException.class,
                    () -> service.register("another-login", password, "Another User", null));
            assertEquals(ErrorCode.INVALID_REQUEST, registrationException.errorCode());

            AuthenticationException changeException = assertThrows(AuthenticationException.class,
                    () -> service.changePassword("test-login", "Secure-pass1", password));
            assertEquals(ErrorCode.INVALID_REQUEST, changeException.errorCode());
        }
    }

    @Test
    void preservesAdministratorChangesWhenInitializedAgain() throws Exception {
        AuthenticationService service = new AuthenticationService(
                new UserRepository(tempDirectory.resolve("users.db")));
        service.ensureAdministrator();
        service.changePassword(AuthenticationService.ADMINISTRATOR_LOGIN, "3553", "New-admin-pass1");
        service.updateProfile(AuthenticationService.ADMINISTRATOR_LOGIN, "New Admin", null);

        service.ensureAdministrator();

        AuthenticationResult administrator = service.login("Admin", "New-admin-pass1");
        assertEquals("New Admin", administrator.nickname());
    }

    private static String encodedPng() throws Exception {
        BufferedImage image = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return Base64.getEncoder().encodeToString(output.toByteArray());
    }
}