package ru.dfs.coordinator.node;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Entity
@Table(name = "storage_nodes")
public class StorageNode {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String address;

    @Column(name = "capacity_bytes", nullable = false)
    private long capacityBytes;

    @Column(name = "used_bytes", nullable = false)
    private long usedBytes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private NodeStatus status;

    @Column(name = "last_heartbeat")
    private LocalDateTime lastHeartbeat;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    protected StorageNode() {
    }

    public StorageNode(String address, long capacityBytes) {
        this.address = address;
        this.capacityBytes = capacityBytes;
        this.usedBytes = 0;
        this.status = NodeStatus.ONLINE;
        this.createdAt = LocalDateTime.now(ZoneOffset.UTC);
    }

    public void heartbeat(long capacityBytes, long usedBytes) {
        this.capacityBytes = capacityBytes;
        this.usedBytes = usedBytes;
        this.status = NodeStatus.ONLINE;
        this.lastHeartbeat = LocalDateTime.now(ZoneOffset.UTC);
    }

    public void markOffline() {
        this.status = NodeStatus.OFFLINE;
    }

    public long freeBytes() {
        return Math.max(0, capacityBytes - usedBytes);
    }

    public Long getId() {
        return id;
    }

    public String getAddress() {
        return address;
    }

    public long getCapacityBytes() {
        return capacityBytes;
    }

    public long getUsedBytes() {
        return usedBytes;
    }

    public NodeStatus getStatus() {
        return status;
    }

    public LocalDateTime getLastHeartbeat() {
        return lastHeartbeat;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
