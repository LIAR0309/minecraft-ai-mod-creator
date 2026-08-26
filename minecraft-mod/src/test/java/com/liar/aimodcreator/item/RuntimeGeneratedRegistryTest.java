package com.liar.aimodcreator.item;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class RuntimeGeneratedRegistryTest {
    @Test
    void replaceAddAndRemoveMirrorWorldRegistryLifecycle() {
        RuntimeGeneratedRegistry.replace(List.of("curry_a41e67"));
        assertTrue(RuntimeGeneratedRegistry.isKnown("curry_a41e67"));
        assertFalse(RuntimeGeneratedRegistry.isKnown("deleted_food"));

        RuntimeGeneratedRegistry.add("blue_apple");
        assertTrue(RuntimeGeneratedRegistry.isKnown("blue_apple"));

        RuntimeGeneratedRegistry.remove("curry_a41e67");
        assertFalse(RuntimeGeneratedRegistry.isKnown("curry_a41e67"));
    }
}
