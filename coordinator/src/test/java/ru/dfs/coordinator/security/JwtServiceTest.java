package ru.dfs.coordinator.security;

import org.junit.jupiter.api.Test;
import ru.dfs.coordinator.config.AppProperties;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtServiceTest {

    private static final String SECRET = "test-secret-test-secret-test-secret-123";

    private JwtService service(String secret, long ttlMinutes) {
        return new JwtService(new AppProperties(new AppProperties.Jwt(secret, ttlMinutes), 1024L));
    }

    @Test
    void generatedTokenIsParsedBack() {
        JwtService service = service(SECRET, 5);
        String token = service.generate(42L, "user@example.com");

        AuthUser user = service.parse(token).orElseThrow();

        assertEquals(42L, user.id());
        assertEquals("user@example.com", user.email());
    }

    @Test
    void tokenSignedWithAnotherSecretIsRejected() {
        String token = service("another-secret-another-secret-12345", 5).generate(1L, "a@b.c");

        assertTrue(service(SECRET, 5).parse(token).isEmpty());
    }

    @Test
    void expiredTokenIsRejected() {
        JwtService service = service(SECRET, -1);
        String token = service.generate(1L, "a@b.c");

        assertTrue(service.parse(token).isEmpty());
    }

    @Test
    void garbageIsRejected() {
        assertTrue(service(SECRET, 5).parse("not-a-token").isEmpty());
    }

    @Test
    void shortSecretIsNotAllowed() {
        assertThrows(IllegalStateException.class, () -> service("short", 5));
    }
}
