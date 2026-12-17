package ru.dfs.coordinator.node;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NodeSelectorTest {

    private static StorageNode node(String address, long capacity, long used) {
        StorageNode node = new StorageNode(address, capacity);
        node.heartbeat(capacity, used);
        return node;
    }

    @Test
    void picksRequestedNumberOfDifferentNodes() {
        List<StorageNode> nodes = List.of(node("b", 100, 0), node("a", 100, 0), node("c", 100, 0));

        List<StorageNode> chosen = NodeSelector.select(nodes, 2, 10, 0);

        assertEquals(2, chosen.size());
        assertEquals("a", chosen.get(0).getAddress());
        assertEquals("b", chosen.get(1).getAddress());
    }

    @Test
    void offsetRotatesStartingNode() {
        List<StorageNode> nodes = List.of(node("a", 100, 0), node("b", 100, 0), node("c", 100, 0));

        assertEquals("b", NodeSelector.select(nodes, 1, 10, 1).get(0).getAddress());
        assertEquals("a", NodeSelector.select(nodes, 1, 10, 3).get(0).getAddress());
    }

    @Test
    void skipsNodesWithoutFreeSpace() {
        List<StorageNode> nodes = List.of(node("a", 100, 95), node("b", 100, 0));

        List<StorageNode> chosen = NodeSelector.select(nodes, 2, 10, 0);

        assertEquals(1, chosen.size());
        assertEquals("b", chosen.get(0).getAddress());
    }

    @Test
    void returnsFewerNodesWhenNotEnoughCandidates() {
        assertEquals(1, NodeSelector.select(List.of(node("a", 100, 0)), 3, 10, 0).size());
    }

    @Test
    void emptyCandidatesGiveEmptyResult() {
        assertTrue(NodeSelector.select(List.of(), 2, 10, 0).isEmpty());
    }
}
