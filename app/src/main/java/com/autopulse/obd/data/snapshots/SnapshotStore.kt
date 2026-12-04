package com.autopulse.obd.data.snapshots

import android.content.Context
import com.autopulse.obd.data.local.DiagnosticSnapshot
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SnapshotStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json,
) {
    private val file: File get() = File(context.filesDir, "diagnostic_snapshots.json")

    @Synchronized
    fun save(snapshot: DiagnosticSnapshot) {
        val all = loadAll().filterNot { it.label == snapshot.label } + snapshot
        persist(all)
    }

    @Synchronized
    fun getByLabel(label: String): DiagnosticSnapshot? = loadAll().lastOrNull { it.label == label }

    @Synchronized
    fun loadAll(): List<DiagnosticSnapshot> {
        if (!file.exists()) return emptyList()
        return runCatching { json.decodeFromString<List<DiagnosticSnapshot>>(file.readText()) }.getOrElse { emptyList() }
    }

    @Synchronized
    fun clear() { runCatching { if (file.exists()) file.delete() } }

    private fun persist(items: List<DiagnosticSnapshot>) {
        runCatching { file.writeText(json.encodeToString(items.sortedBy { it.createdAtMs })) }
    }
}
