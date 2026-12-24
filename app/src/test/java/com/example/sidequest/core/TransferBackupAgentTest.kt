package com.example.sidequest.core

import android.app.backup.BackupAgent
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.sidequest.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.xmlpull.v1.XmlPullParser

@RunWith(RobolectricTestRunner::class)
class TransferBackupAgentTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun onlyADirectTransferCarriesData() {
        assertTrue(TransferBackupAgent.isDeviceTransfer(BackupAgent.FLAG_DEVICE_TO_DEVICE_TRANSFER))
        assertTrue(
            TransferBackupAgent.isDeviceTransfer(
                BackupAgent.FLAG_DEVICE_TO_DEVICE_TRANSFER or BackupAgent.FLAG_CLIENT_SIDE_ENCRYPTION_ENABLED,
            ),
        )
        assertFalse(TransferBackupAgent.isDeviceTransfer(0))
        assertFalse(TransferBackupAgent.isDeviceTransfer(BackupAgent.FLAG_CLIENT_SIDE_ENCRYPTION_ENABLED))
    }

    /** A new phone drops every file that one of the lists leaves out. */
    @Test
    fun allBackupRulesListTheSameFiles() {
        val rules = includes(R.xml.data_extraction_rules)
        val transfer = rules.getValue("device-transfer")
        assertEquals(transfer, rules.getValue("cloud-backup"))
        assertEquals(transfer, includes(R.xml.backup_rules).getValue("full-backup-content"))
        assertTrue("database/sidequest.db-wal" in transfer)
        assertTrue("file/artifacts/" in transfer)
        assertTrue(transfer.none { "firebase" in it || it.endsWith("/.") })
    }

    private fun includes(resource: Int): Map<String, Set<String>> {
        val found = mutableMapOf<String, MutableSet<String>>()
        var section = ""
        context.resources.getXml(resource).use { xml ->
            while (xml.next() != XmlPullParser.END_DOCUMENT) {
                if (xml.eventType != XmlPullParser.START_TAG) continue
                if (xml.name == "include") {
                    found.getOrPut(section) { mutableSetOf() } +=
                        xml.getAttributeValue(null, "domain") + "/" + xml.getAttributeValue(null, "path")
                } else {
                    section = xml.name
                }
            }
        }
        return found
    }
}
