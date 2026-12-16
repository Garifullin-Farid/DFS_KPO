package ru.dfs.coordinator.chunk;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import ru.dfs.coordinator.node.StorageNode;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Entity
@Table(name = "chunk_replicas")
public class ChunkReplica {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "chunk_id", nullable = false)
    private Chunk chunk;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "node_id", nullable = false)
    private StorageNode node;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReplicaStatus status;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    protected ChunkReplica() {
    }

    public ChunkReplica(Chunk chunk, StorageNode node) {
        this.chunk = chunk;
        this.node = node;
        this.status = ReplicaStatus.OK;
        this.createdAt = LocalDateTime.now(ZoneOffset.UTC);
    }

    public void markCorrupted() {
        this.status = ReplicaStatus.CORRUPTED;
    }

    public Long getId() {
        return id;
    }

    public Chunk getChunk() {
        return chunk;
    }

    public StorageNode getNode() {
        return node;
    }

    public ReplicaStatus getStatus() {
        return status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
