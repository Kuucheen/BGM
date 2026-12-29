package io.github.kuucheen.bettergithub

import android.app.backup.BackupAgent
import android.app.backup.BackupDataInput
import android.app.backup.BackupDataOutput
import android.os.ParcelFileDescriptor
import io.github.kuucheen.bettergithub.core.data.appSettings
import io.github.kuucheen.bettergithub.core.designsystem.generated.AppIcon

/**
 * Backups contain the chosen icon, but a newly installed app always starts with the default one. Android backs up the files by itself
 * (`fullBackupOnly` in the manifest) and runs this without [BetterGitHubApplication], so nothing can be injected here.
 */
class RestoreAgent : BackupAgent() {
    override fun onRestoreFinished() = LauncherIcon.change(this, AppIcon.named(appSettings(this).appIcon.value))

    override fun onBackup(oldState: ParcelFileDescriptor?, data: BackupDataOutput?, newState: ParcelFileDescriptor?) = Unit

    override fun onRestore(data: BackupDataInput?, appVersionCode: Int, newState: ParcelFileDescriptor?) = Unit
}
