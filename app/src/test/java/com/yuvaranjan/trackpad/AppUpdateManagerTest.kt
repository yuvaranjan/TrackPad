package com.yuvaranjan.trackpad

import com.yuvaranjan.trackpad.update.AppUpdateManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateManagerTest {
    private val manager = AppUpdateManager()

    @Test
    fun `isNewerVersion detects semantic version bumps`() {
        assertTrue(manager.isNewerVersion("1.2.0", "1.1.0"))
        assertTrue(manager.isNewerVersion("v2.0.0", "1.9.9"))
        assertTrue(manager.isNewerVersion("1.2.1", "1.2.0"))
        assertFalse(manager.isNewerVersion("1.2.0", "1.2.0"))
        assertFalse(manager.isNewerVersion("1.1.0", "1.2.0"))
        assertFalse(manager.isNewerVersion("invalid", "1.2.0"))
    }
}
