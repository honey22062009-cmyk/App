package com.example.data.backup

import android.content.Context
import android.net.Uri
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import android.database.sqlite.SQLiteDatabase
import com.example.data.db.AppDatabase
import com.example.data.preferences.FocusSessionPreferences
import com.example.data.preferences.LocalUserDatabase
import com.example.data.preferences.PersonalProgressPreferences
import com.example.data.preferences.SettingsPreferences
import com.example.data.repository.AppBlockerRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import org.json.JSONObject
import java.nio.charset.StandardCharsets

object BackupManager {
    class RestoreException(
        message: String,
        val restartRequired: Boolean,
        cause: Throwable? = null
    ) : Exception(message, cause)

    private val allowedFiles = setOf(
        "strict_blocker.db",
        "strict_blocker.db-wal",
        "strict_blocker.db-shm",
        "strict_blocker_users.db",
        "strict_blocker_users.db-wal",
        "strict_blocker_users.db-shm",
        "strict_blocker_settings.preferences_pb",
        "strict_blocker_focus.preferences_pb",
        "strict_blocker_habits.preferences_pb"
    )

    suspend fun export(context: Context, repository: AppBlockerRepository, destination: Uri) =
        withContext(Dispatchers.IO) {
            repository.database.openHelper.writableDatabase
                .query("PRAGMA wal_checkpoint(FULL)")
                .use { it.moveToFirst() }
            LocalUserDatabase.getInstance(context).openHelper.writableDatabase
                .query("PRAGMA wal_checkpoint(FULL)")
                .use { it.moveToFirst() }
            // Checkpoint both local Room databases before snapshotting; keep them open for the live app.
            val candidates = listOf(
                context.getDatabasePath("strict_blocker.db"),
                File(context.getDatabasePath("strict_blocker.db").path + "-wal"),
                File(context.getDatabasePath("strict_blocker.db").path + "-shm"),
                context.getDatabasePath("strict_blocker_users.db"),
                File(context.getDatabasePath("strict_blocker_users.db").path + "-wal"),
                File(context.getDatabasePath("strict_blocker_users.db").path + "-shm"),
                File(context.filesDir, "datastore/strict_blocker_settings.preferences_pb"),
                File(context.filesDir, "datastore/strict_blocker_focus.preferences_pb"),
                File(context.filesDir, "datastore/strict_blocker_habits.preferences_pb")
            )
            val output = context.contentResolver.openOutputStream(destination)
                ?: error("Could not open the selected backup destination.")
            ZipOutputStream(output.buffered()).use { zip ->
                zip.putNextEntry(ZipEntry("strict-blocker-backup.txt"))
                zip.write("Strict Blocker backup\nformat=2\ncreatedAt=${System.currentTimeMillis()}\n".toByteArray())
                zip.closeEntry()
                candidates.filter { it.exists() && it.name in allowedFiles }.forEach { file ->
                    zip.putNextEntry(ZipEntry(file.name))
                    file.inputStream().buffered().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        }

    suspend fun restore(context: Context, source: Uri): Int = withContext(Dispatchers.IO) {
        val rawInput = context.contentResolver.openInputStream(source) ?: error("Could not read the selected backup.")
        val input = BufferedInputStream(rawInput)
        input.mark(8)
        val firstByte = input.read()
        input.reset()

        if (firstByte == '{'.code) {
            val jsonBytes = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var totalJsonBytes = 0
            try {
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    totalJsonBytes += count
                    require(totalJsonBytes <= 10 * 1024 * 1024) { "JSON backup is larger than 10 MB." }
                    jsonBytes.write(buffer, 0, count)
                }
            } finally {
                input.close()
            }
            val json = String(jsonBytes.toByteArray(), StandardCharsets.UTF_8)
            val entries = SettingsPreferences(context).importLegacyBackupJson(json)
            PersonalProgressPreferences(context).importLegacyBackup(entries)
            val focusEntry = entries.optJSONObject("focus_session_records_v1")
            val focusRecords = if (focusEntry?.optString("type") == "string_set") {
                val values = focusEntry.optJSONArray("value")
                buildSet {
                    if (values != null) {
                        for (index in 0 until values.length()) {
                            values.optString(index).takeIf { it.isNotBlank() }?.let(::add)
                        }
                    }
                }
            } else emptySet()
            FocusSessionPreferences(context).importLegacyRecords(focusRecords)
            return@withContext entries.length()
        }

        val staging = File(context.cacheDir, "strict-blocker-restore-${System.currentTimeMillis()}").apply { mkdirs() }
        val rollback = File(context.cacheDir, "strict-blocker-rollback-${System.currentTimeMillis()}").apply { mkdirs() }
        val seenFiles = mutableSetOf<String>()
        var totalBytes = 0L
        var imported = 0
        var databasesClosed = false
        var rollbackSucceeded = true
        val preparedFiles = mutableListOf<Pair<File, File>>()
        val originalFiles = mutableMapOf<File, Boolean>()

        fun targetFor(name: String): File = when (name) {
            "strict_blocker.db", "strict_blocker.db-wal", "strict_blocker.db-shm",
            "strict_blocker_users.db", "strict_blocker_users.db-wal", "strict_blocker_users.db-shm" ->
                File(context.getDatabasePath("strict_blocker.db").parentFile!!, name)
            else -> File(File(context.filesDir, "datastore"), name)
        }

        try {
            ZipInputStream(input).use { zip ->
                var entryCount = 0
                while (true) {
                    val entry = zip.nextEntry ?: break
                    entryCount += 1
                    require(entryCount <= 64) { "Backup contains too many ZIP entries." }

                    val name = entry.name
                    val shouldExtract = !entry.isDirectory && name in allowedFiles
                    if (shouldExtract) {
                        require(seenFiles.add(name)) { "Backup contains a duplicate file: $name." }
                        imported += 1
                    }

                    val target = if (shouldExtract) File(staging, name) else null
                    val output = target?.outputStream()?.buffered()
                    try {
                        val buffer = ByteArray(8192)
                        while (true) {
                            val count = zip.read(buffer)
                            if (count < 0) break
                            totalBytes += count
                            require(totalBytes <= 100L * 1024L * 1024L) {
                                "Backup is larger than 100 MB."
                            }
                            output?.write(buffer, 0, count)
                        }
                    } finally {
                        output?.close()
                    }
                    zip.closeEntry()
                }
            }
            require(imported > 0) { "This file does not contain a supported Strict Blocker backup." }

            // Validate every staged SQLite database before touching live data.
            listOf("strict_blocker.db", "strict_blocker_users.db").forEach { databaseName ->
                val stagedDb = File(staging, databaseName)
                if (stagedDb.exists()) {
                    val check = SQLiteDatabase.openDatabase(
                        stagedDb.absolutePath,
                        null,
                        SQLiteDatabase.OPEN_READONLY
                    )
                    try {
                        check.rawQuery("PRAGMA quick_check", null).use { cursor ->
                            require(cursor.moveToFirst() && cursor.getString(0) == "ok") {
                                "The $databaseName database in this backup is damaged."
                            }
                        }
                    } finally {
                        check.close()
                    }
                }
            }

            val stagedFiles = staging.listFiles()?.filter { it.isFile }.orEmpty()
            require(stagedFiles.isNotEmpty()) { "The backup does not contain any restorable files." }
            val databaseNames = setOf(
                "strict_blocker.db",
                "strict_blocker.db-wal",
                "strict_blocker.db-shm",
                "strict_blocker_users.db",
                "strict_blocker_users.db-wal",
                "strict_blocker_users.db-shm"
            )
            val hasDatabaseFiles = stagedFiles.any { it.name in databaseNames }

            // Prepare replacement files beside their destinations before closing Room.
            // If storage is full or a copy fails, live data is still untouched.
            stagedFiles.forEach { stagedFile ->
                val target = targetFor(stagedFile.name)
                target.parentFile?.let { parent ->
                    if (!parent.exists() && !parent.mkdirs()) {
                        throw IOException("Could not prepare the restore destination.")
                    }
                }
                val temporary = File(
                    target.parentFile,
                    ".${target.name}.restore-${System.nanoTime()}"
                )
                stagedFile.copyTo(temporary, overwrite = false)
                preparedFiles += stagedFile to temporary
            }

            // Take a rollback snapshot of every destination that will be replaced.
            preparedFiles.forEach { (stagedFile, _) ->
                val target = targetFor(stagedFile.name)
                originalFiles[target] = target.exists()
                if (target.exists()) {
                    target.copyTo(File(rollback, stagedFile.name), overwrite = false)
                }
            }

            if (hasDatabaseFiles) {
                AppDatabase.closeInstance()
                LocalUserDatabase.closeInstance()
                databasesClosed = true
            }

            try {
                preparedFiles.forEach { (stagedFile, temporary) ->
                    val target = targetFor(stagedFile.name)
                    if (!temporary.renameTo(target)) {
                        // Some filesystems do not replace an existing file via renameTo.
                        if (target.exists() && !target.delete()) {
                            throw IOException("Could not replace ${stagedFile.name}.")
                        }
                        if (!temporary.renameTo(target)) {
                            throw IOException("Could not install ${stagedFile.name}.")
                        }
                    }
                }
            } catch (failure: Exception) {
                originalFiles.forEach { (target, existedBefore) ->
                    try {
                        if (existedBefore) {
                            val savedCopy = File(rollback, target.name)
                            check(savedCopy.isFile) {
                                "Rollback copy for ${target.name} is missing."
                            }
                            savedCopy.copyTo(target, overwrite = true)
                        } else {
                            target.delete()
                        }
                    } catch (rollbackError: Exception) {
                        rollbackSucceeded = false
                        failure.addSuppressed(rollbackError)
                    }
                }

                val message = if (rollbackSucceeded) {
                    "Restore failed. The previous files were restored."
                } else {
                    "Restore failed and automatic rollback was incomplete. Keep the current backup and contact support."
                }
                throw RestoreException(message, restartRequired = databasesClosed, cause = failure)
            }

            imported
        } finally {
            preparedFiles.forEach { (_, temporary) -> temporary.delete() }
            staging.deleteRecursively()
            if (rollbackSucceeded) rollback.deleteRecursively()
        }
    }
}
