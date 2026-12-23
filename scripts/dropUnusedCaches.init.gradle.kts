// Drops from Gradle's caches what no build has used for a day. CI's test job runs a build with it
// before it saves the caches, when it had started from an earlier version's: the libraries and the
// Gradle that the new build files replaced would otherwise stay in them for good.
beforeSettings {
    caches {
        cleanup = Cleanup.ALWAYS
        listOf(releasedWrappers, snapshotWrappers, downloadedResources, createdResources).forEach {
            it.setRemoveUnusedEntriesAfterDays(1)
        }
    }
}
