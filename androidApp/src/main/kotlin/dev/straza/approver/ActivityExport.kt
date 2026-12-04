package dev.straza.approver

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import dev.straza.approver.shared.flow.ActivitySnapshot
import java.io.File
import java.io.IOException

/**
 * Shares a CSV export of the Activity feed through the system share sheet.
 *
 * The file lives in the app's private cache and reaches the one app the user
 * picks through a FileProvider content URI with a read grant for that single
 * intent. It carries only what [dev.straza.approver.shared.flow.ActivityCsv]
 * put in it: no token, key or challenge.
 */
internal object ActivityExport {

    /** share writes [csv] as [fileName] and opens the chooser. It returns false when either failed. */
    fun share(context: Context, csv: String, fileName: String, subjectLabel: String): Boolean = try {
        val dir = exportsDir(context).apply { mkdirs() }
        // Keep only the newest export.
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, fileName)
        file.writeText(csv)

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Straza activity - $subjectLabel")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            Intent.createChooser(send, "Export activity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        true
    } catch (_: IOException) {
        false
    } catch (_: RuntimeException) {
        false
    }

    /**
     * sweep deletes the exports older than 15 minutes. The receiving app may
     * read the file after the chooser has closed, so a newer one is kept.
     */
    fun sweep(context: Context) {
        val now = System.currentTimeMillis()
        exportsDir(context).listFiles()?.forEach {
            if (ActivitySnapshot.isStaleExport(it.lastModified(), now)) it.delete()
        }
    }

    private fun exportsDir(context: Context) = File(context.cacheDir, "exports")
}
