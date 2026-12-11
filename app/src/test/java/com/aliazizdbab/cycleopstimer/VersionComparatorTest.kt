package com.aliazizdbab.cycleopstimer

import com.aliazizdbab.cycleopstimer.update.VersionComparator
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionComparatorTest {

    @Test
    fun newerPatchMinorMajorVersionsAreDetected() {
        assertTrue(VersionComparator.isNewerVersion("v1.0.1", "1.0.0"))
        assertTrue(VersionComparator.isNewerVersion("v1.2.0", "1.1.9"))
        assertTrue(VersionComparator.isNewerVersion("v2.0.0", "1.9.9"))
    }

    @Test
    fun equalOrOlderVersionsAreNotNewer() {
        assertFalse(VersionComparator.isNewerVersion("v1.0.0", "1.0.0"))
        assertFalse(VersionComparator.isNewerVersion("1.0.0", "v1.0.0"))
        assertFalse(VersionComparator.isNewerVersion("v0.9.9", "1.0.0"))
    }

    @Test
    fun stableReleaseBeatsDebugOrBetaSameCore() {
        assertTrue(VersionComparator.isNewerVersion("v1.0.0", "1.0.0-debug"))
        assertFalse(VersionComparator.isNewerVersion("v1.0.0-beta.1", "1.0.0"))
    }
}
