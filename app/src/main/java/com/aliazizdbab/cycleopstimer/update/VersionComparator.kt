package com.aliazizdbab.cycleopstimer.update

object VersionComparator {

    /**
     * Returns true if [remoteTag] is strictly newer than [installedVersion].
     * Supports prefixes like "v1.2.3", suffixes like "-debug" or "-beta.1", and arbitrary segment counts.
     */
    fun isNewerVersion(remoteTag: String, installedVersion: String): Boolean {
        val remoteParts = parseNumericCore(remoteTag)
        val installedParts = parseNumericCore(installedVersion)
        val maxLen = maxOf(remoteParts.size, installedParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val l = installedParts.getOrElse(i) { 0 }
            if (r != l) return r > l
        }
        // If numeric cores are identical, a stable release is newer than a pre-release (e.g. 1.0.0 > 1.0.0-debug)
        val remotePre = hasPreReleaseSuffix(remoteTag)
        val installedPre = hasPreReleaseSuffix(installedVersion)
        return !remotePre && installedPre
    }

    private fun parseNumericCore(raw: String): List<Int> {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V")
        val core = cleaned.substringBefore('-').substringBefore('+')
        return core.split('.').map { segment ->
            segment.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
        }
    }

    private fun hasPreReleaseSuffix(raw: String): Boolean {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V")
        return cleaned.contains('-')
    }
}
