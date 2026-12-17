package com.velora.music.feature.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Backups made under the earlier names must still restore: Zaneva (format "zaneva-backup", database/zaneva.db) and
 * Auralys (format "auralys-backup", database/auralys.db).
 */
class BackupFormatTest {
    @Test
    fun newBackupsAreWrittenUnderTheNewNames() {
        assertEquals("velora-backup", BackupFormat.FORMAT)
        assertEquals("velora.db", BackupFormat.DB_NAME)
    }

    @Test
    fun everyFormatNameIsRead() {
        assertTrue(BackupFormat.isBackupFormat("velora-backup"))
        assertTrue(BackupFormat.isBackupFormat("zaneva-backup"))
        assertTrue(BackupFormat.isBackupFormat("auralys-backup"))
        assertFalse(BackupFormat.isBackupFormat("Velora-Backup"))
        assertFalse(BackupFormat.isBackupFormat("something-else"))
        assertFalse(BackupFormat.isBackupFormat(""))
        assertFalse(BackupFormat.isBackupFormat(null))
    }

    @Test
    fun databaseFilesOfEveryNameAreStagedUnderTheNewName() {
        for (base in listOf("velora.db", "zaneva.db", "auralys.db")) {
            assertEquals("velora.db", BackupFormat.stagedDbName(base))
            assertEquals("velora.db-wal", BackupFormat.stagedDbName("$base-wal"))
            assertEquals("velora.db-shm", BackupFormat.stagedDbName("$base-shm"))
        }
    }

    @Test
    fun otherFilesInTheDatabaseFolderAreIgnored() {
        assertNull(BackupFormat.stagedDbName("auralys.db-journal"))
        assertNull(BackupFormat.stagedDbName("zaneva.db-journal"))
        assertNull(BackupFormat.stagedDbName("velora.dbx"))
        assertNull(BackupFormat.stagedDbName("other.db"))
        assertNull(BackupFormat.stagedDbName("../velora.db"))
        assertNull(BackupFormat.stagedDbName(""))
    }
}
