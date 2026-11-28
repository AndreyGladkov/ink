package io.github.andreygladkov.inknotes.settings

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import io.github.andreygladkov.inknotes.vault.Vault

object VaultPicker {
    private const val REQUEST = 0x7a5d

    @Suppress("DEPRECATION")
    fun open(activity: Activity): Boolean = try {
        activity.startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION), REQUEST)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }

    fun choseVault(activity: Activity, requestCode: Int, resultCode: Int, data: Intent?): Boolean {
        val tree = data?.data?.takeIf { requestCode == REQUEST && resultCode == Activity.RESULT_OK } ?: return false
        Vault(activity).choose(tree)
        return true
    }
}
