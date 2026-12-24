package com.example.sidequest.core

import android.app.backup.BackupAgent
import android.app.backup.BackupDataInput
import android.app.backup.BackupDataOutput
import android.app.backup.FullBackupDataOutput
import android.os.Build
import android.os.ParcelFileDescriptor

/**
 * Hands the player's adventures over only when Android copies them straight to a new phone, never to a cloud
 * backup. The backup rules can't express this alone: a new phone also checks the files it receives against
 * the cloud rules, so excluding everything there would silently drop the transfer as well.
 *
 * Android runs this without the app's own Application class, so nothing here may use the app's services.
 */
class TransferBackupAgent : BackupAgent() {
    override fun onFullBackup(data: FullBackupDataOutput) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && isDeviceTransfer(data.transportFlags)) super.onFullBackup(data)
    }

    // Key-value backups are switched off in the manifest.
    override fun onBackup(oldState: ParcelFileDescriptor?, data: BackupDataOutput?, newState: ParcelFileDescriptor?) = Unit

    override fun onRestore(data: BackupDataInput?, appVersionCode: Int, newState: ParcelFileDescriptor?) = Unit

    internal companion object {
        /** [BackupAgent.FLAG_DEVICE_TO_DEVICE_TRANSFER], which is only declared since Android 9. */
        private const val DEVICE_TRANSFER_FLAG = 2

        fun isDeviceTransfer(transportFlags: Int): Boolean = transportFlags and DEVICE_TRANSFER_FLAG != 0
    }
}
