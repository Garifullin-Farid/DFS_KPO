package ru.dfs.coordinator.it;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import ru.dfs.coordinator.profile.ProfileResponse;
import ru.dfs.coordinator.profile.ProfileService;
import ru.dfs.coordinator.profile.QuotaService;
import ru.dfs.coordinator.user.User;
import ru.dfs.coordinator.user.UserRepository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class QuotaIT {

    @Autowired
    private UserRepository users;

    @Autowired
    private QuotaService quotaService;

    @Autowired
    private ProfileService profileService;

    @Test
    void reserveAndReleaseRespectLimit() {
        User user = users.save(new User("quota-" + System.nanoTime() + "@example.com", "hash", 100));
        long id = user.getId();

        assertTrue(quotaService.tryReserve(id, 60));
        assertFalse(quotaService.tryReserve(id, 50), "превышение лимита должно быть отклонено");

        quotaService.release(id, 30);
        assertTrue(quotaService.tryReserve(id, 50));

        ProfileResponse profile = profileService.getProfile(id);
        assertEquals(80, profile.usedBytes());
        assertEquals(20, profile.freeBytes());
    }

    @Test
    void releaseNeverGoesBelowZero() {
        User user = users.save(new User("quota0-" + System.nanoTime() + "@example.com", "hash", 100));
        long id = user.getId();

        quotaService.release(id, 500);

        assertEquals(0, profileService.getProfile(id).usedBytes());
    }
}
