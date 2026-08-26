package com.liar.aimodcreator.item;

import java.util.Collection;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class RuntimeGeneratedRegistry {
    private static final Set<String> IDS = ConcurrentHashMap.newKeySet();
    private static volatile boolean loaded;

    private RuntimeGeneratedRegistry() { }

    public static void replace(Collection<String> ids) {
        IDS.clear();
        IDS.addAll(ids);
        loaded = true;
    }

    public static void add(String itemId) {
        IDS.add(itemId);
        loaded = true;
    }

    public static void remove(String itemId) {
        IDS.remove(itemId);
        loaded = true;
    }

    public static boolean isKnown(String itemId) {
        return !loaded || IDS.contains(itemId);
    }
}
