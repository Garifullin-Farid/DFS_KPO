package ru.dfs.coordinator.node;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StorageNodeRepository extends JpaRepository<StorageNode, Long> {

    List<StorageNode> findByStatus(NodeStatus status);

    boolean existsByAddress(String address);
}
