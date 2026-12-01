package org.gelecekbilimde.data.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Otomatik yedek: kullanıcının seçtiği bir klasöre (ör. Belgeler, Nextcloud / Drive klasörü) her gün yedek
 * dosyası yazılır. Dosya uygulamanın dışında olduğu için uygulama silinse ya da F-Droid ile Play arasında
 * geçilse de kalır; Ayarlar > Geri yükle ile geri alınır. Sunucu yok; dosyayı yalnızca kullanıcı görür.
 */
object AutoBackup {

    const val FILE_NAME = "gelecek-bilimde-otomatik-yedek.json"
    private const val PREFS = "otomatik_yedek"
    private const val KEY_FOLDER = "folder"
    private const val KEY_LAST = "last"
    private const val KEY_FAILED = "failed"
    private const val WORK_DAILY = "auto-backup"
    private const val WORK_NOW = "auto-backup-now"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun folder(context: Context): Uri? = prefs(context).getString(KEY_FOLDER, null)?.let(Uri::parse)

    fun isEnabled(context: Context) = folder(context) != null

    fun enable(context: Context, tree: Uri) {
        context.contentResolver.takePersistableUriPermission(
            tree, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        )
        prefs(context).edit().putString(KEY_FOLDER, tree.toString()).remove(KEY_FAILED).apply()
        schedule(context)
        runNow(context)
    }

    fun disable(context: Context) {
        folder(context)?.let { uri ->
            runCatching {
                context.contentResolver.releasePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
        }
        prefs(context).edit().clear().apply()
        WorkManager.getInstance(context).cancelUniqueWork(WORK_DAILY)
    }

    /** Uygulama açılırken: açıksa günlük yedeği sürdürür. */
    fun schedule(context: Context) {
        if (!isEnabled(context)) return
        val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(1, TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiresStorageNotLow(true).build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_DAILY, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun runNow(context: Context) {
        WorkManager.getInstance(context)
            .enqueueUniqueWork(WORK_NOW, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<AutoBackupWorker>().build())
    }

    fun lastBackup(context: Context): Long = prefs(context).getLong(KEY_LAST, 0L)

    fun lastFailed(context: Context): Boolean = prefs(context).getBoolean(KEY_FAILED, false)

    /** Klasörün görünen adı (ör. "Documents"). */
    fun folderName(context: Context): String? = folder(context)?.let { tree ->
        runCatching {
            val doc = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            context.contentResolver.query(doc, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull()
    }

    /** Ayarlar'daki açıklama satırı. */
    fun status(folderName: String?, last: Long, failed: Boolean, now: Long = System.currentTimeMillis()): String {
        val where = folderName?.let { "Klasör: $it" } ?: "Klasör seçildi"
        val whenText = when {
            failed -> "son yedek yazılamadı; klasörü yeniden seç"
            last == 0L -> "ilk yedek hazırlanıyor"
            now - last < 60_000 -> "son yedek: az önce"
            else -> "son yedek: " + SimpleDateFormat("d MMMM HH:mm", Locale("tr")).format(Date(last))
        }
        return "$where · $whenText. Her gün yazılır; dokununca şimdi yedekler."
    }

    /** Yedeği klasördeki dosyanın üstüne yazar (yoksa oluşturur). */
    suspend fun write(context: Context, json: String) = withContext(Dispatchers.IO) {
        val tree = folder(context) ?: return@withContext
        val resolver = context.contentResolver
        val treeId = DocumentsContract.getTreeDocumentId(tree)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, treeId)
        val existing = resolver.query(
            children,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null, null, null
        )?.use { cursor ->
            var id: String? = null
            while (cursor.moveToNext()) {
                if (cursor.getString(1) == FILE_NAME) { id = cursor.getString(0); break }
            }
            id
        }
        val target = existing?.let { DocumentsContract.buildDocumentUriUsingTree(tree, it) }
            ?: DocumentsContract.createDocument(
                resolver, DocumentsContract.buildDocumentUriUsingTree(tree, treeId), "application/json", FILE_NAME
            )
            ?: throw java.io.IOException("Yedek dosyası oluşturulamadı")
        resolver.openOutputStream(target, "wt")?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            ?: throw java.io.IOException("Yedek dosyası açılamadı")
    }

    internal fun markResult(context: Context, success: Boolean) {
        val edit = prefs(context).edit().putBoolean(KEY_FAILED, !success)
        if (success) edit.putLong(KEY_LAST, System.currentTimeMillis())
        edit.apply()
    }

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Dependencies {
        fun backupManager(): BackupManager
    }
}

class AutoBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val context = applicationContext
        if (!AutoBackup.isEnabled(context)) return Result.success()
        return runCatching {
            val manager = EntryPointAccessors.fromApplication(context, AutoBackup.Dependencies::class.java).backupManager()
            AutoBackup.write(context, manager.export())
        }.fold(
            onSuccess = { AutoBackup.markResult(context, true); Result.success() },
            onFailure = { AutoBackup.markResult(context, false); Result.success() }
        )
    }
}
