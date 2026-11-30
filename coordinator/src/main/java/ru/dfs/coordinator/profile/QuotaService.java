package ru.dfs.coordinator.profile;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.dfs.coordinator.user.UserRepository;

@Service
public class QuotaService {

    private final UserRepository users;

    public QuotaService(UserRepository users) {
        this.users = users;
    }

    @Transactional
    public boolean tryReserve(long userId, long bytes) {
        if (bytes < 0) {
            throw new IllegalArgumentException("Размер не может быть отрицательным");
        }
        return users.reserve(userId, bytes) == 1;
    }

    @Transactional
    public void release(long userId, long bytes) {
        if (bytes < 0) {
            throw new IllegalArgumentException("Размер не может быть отрицательным");
        }
        users.release(userId, bytes);
    }
}
