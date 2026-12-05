package ru.dfs.coordinator.file;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FileEntryRepository extends JpaRepository<FileEntry, Long> {

    List<FileEntry> findByOwnerIdAndStatusOrderByCreatedAtDesc(Long ownerId, FileStatus status);

    Optional<FileEntry> findByIdAndOwnerId(Long id, Long ownerId);
}
