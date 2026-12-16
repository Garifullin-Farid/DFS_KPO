package ru.dfs.coordinator.chunk;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ChunkRepository extends JpaRepository<Chunk, Long> {

    long countByFileId(Long fileId);

    List<Chunk> findByFileIdOrderByChunkIndex(Long fileId);

    @Query("select c from Chunk c join fetch c.file f "
            + "where f.status = ru.dfs.coordinator.file.FileStatus.READY and "
            + "(select count(r) from ChunkReplica r where r.chunk = c "
            + "and r.status = ru.dfs.coordinator.chunk.ReplicaStatus.OK "
            + "and r.node.status = ru.dfs.coordinator.node.NodeStatus.ONLINE) < :factor")
    List<Chunk> findUnderReplicated(@Param("factor") long factor);
}
