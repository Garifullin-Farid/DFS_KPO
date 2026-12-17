package ru.dfs.coordinator.node;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class NodeSelector {

    private NodeSelector() {
    }

    public static List<StorageNode> select(List<StorageNode> candidates, int count, long size, int offset) {
        List<StorageNode> fit = candidates.stream()
                .filter(n -> n.freeBytes() >= size)
                .sorted(Comparator.comparing(StorageNode::getAddress))
                .toList();
        List<StorageNode> result = new ArrayList<>();
        for (int i = 0; i < fit.size() && result.size() < count; i++) {
            result.add(fit.get(Math.floorMod(offset + i, fit.size())));
        }
        return result;
    }
}
