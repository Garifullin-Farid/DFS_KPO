package ru.dfs.coordinator.chunk;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ChunkReplicaRepository extends JpaRepository<ChunkReplica, Long> {

    @Query("select r from ChunkReplica r join fetch r.node join fetch r.chunk c "
            + "where c.file.id = :fileId order by c.chunkIndex")
    List<ChunkReplica> findAllByFileId(@Param("fileId") Long fileId);

    @Query("select r from ChunkReplica r join fetch r.node join fetch r.chunk where r.chunk.id = :chunkId")
    List<ChunkReplica> findAllByChunkId(@Param("chunkId") Long chunkId);

    @Query("select r from ChunkReplica r join fetch r.node join fetch r.chunk where r.status = :status")
    List<ChunkReplica> findAllByStatus(@Param("status") ReplicaStatus status);

    long countByNodeId(Long nodeId);
}
