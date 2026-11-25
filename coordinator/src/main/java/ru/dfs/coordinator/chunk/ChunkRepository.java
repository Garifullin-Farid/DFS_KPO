package ru.dfs.coordinator.chunk;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ChunkRepository extends JpaRepository<Chunk, Long> {

    long countByFileId(Long fileId);
}
