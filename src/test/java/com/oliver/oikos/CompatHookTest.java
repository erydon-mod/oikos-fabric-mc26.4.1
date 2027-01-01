package com.oliver.oikos;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CompatHookTest {
    @Test void onlyUseTheTestedCollisionSweeper() {
        assertTrue(OikosMixinPlugin.supportsSweeper("0.27.1+mc26.4"));
        assertFalse(OikosMixinPlugin.supportsSweeper(null));
        assertFalse(OikosMixinPlugin.supportsSweeper("0.11.4"));
        assertFalse(OikosMixinPlugin.supportsSweeper("0.27.1+mc26.4-experimental"));
    }
}
