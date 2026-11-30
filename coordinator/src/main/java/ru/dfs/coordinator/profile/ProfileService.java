package ru.dfs.coordinator.profile;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.dfs.coordinator.common.ApiException;
import ru.dfs.coordinator.user.User;
import ru.dfs.coordinator.user.UserRepository;

import java.time.ZoneOffset;

@Service
public class ProfileService {

    private final UserRepository users;

    public ProfileService(UserRepository users) {
        this.users = users;
    }

    @Transactional(readOnly = true)
    public ProfileResponse getProfile(long userId) {
        User user = users.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Пользователь не найден"));
        long free = Math.max(0, user.getQuotaBytes() - user.getUsedBytes());
        return new ProfileResponse(
                user.getId(),
                user.getEmail(),
                user.getQuotaBytes(),
                user.getUsedBytes(),
                free,
                user.getCreatedAt().toInstant(ZoneOffset.UTC));
    }
}
