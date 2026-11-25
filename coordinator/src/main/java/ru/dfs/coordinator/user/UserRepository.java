package ru.dfs.coordinator.user;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = "UPDATE users SET used_bytes = used_bytes + :size "
            + "WHERE id = :id AND used_bytes + :size <= quota_bytes", nativeQuery = true)
    int reserve(@Param("id") Long id, @Param("size") long size);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = "UPDATE users SET used_bytes = GREATEST(used_bytes - :size, 0) WHERE id = :id",
            nativeQuery = true)
    int release(@Param("id") Long id, @Param("size") long size);
}
