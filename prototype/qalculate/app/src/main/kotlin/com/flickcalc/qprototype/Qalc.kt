// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Vaibhav0278
package com.flickcalc.qprototype

import android.content.Context
import android.system.Os
import com.flickcalc.app.QalcBackend
import java.io.File
import java.util.concurrent.Executors

/** The order matches the status numbers in engine.h. */
enum class Status { OK, FAILED, TIMED_OUT }

data class Answer(val status: Status, val result: String, val parsed: String, val messages: String)

/**
 * Kotlin side of libkalcq.so. libqalculate recurses deeply and handles one calculation at a time,
 * so [start] and [evaluate] must be called from inside [post]. [cancel] may be called from anywhere.
 */
object Qalc {
    private val worker = Executors.newSingleThreadExecutor { Thread(null, it, "qalc", 16L shl 20) }
    private var started = false

    fun post(work: () -> Unit) = worker.execute(work)

    /** Loads the engine once. Returns the error, or null when ready. */
    fun start(context: Context): String? {
        if (started) return null
        System.loadLibrary("kalcq")
        // libqalculate reads its definitions from files, so they are unpacked from the APK.
        val definitions = File(context.noBackupFilesDir, "definitions").apply { mkdirs() }
        for (name in context.assets.list("definitions").orEmpty()) {
            context.assets.open("definitions/$name").use { input ->
                File(definitions, name).outputStream().use { input.copyTo(it) }
            }
        }
        // Keep anything the library writes inside the app's own storage.
        Os.setenv("HOME", context.noBackupFilesDir.path, true)
        Os.setenv("QALCULATE_USER_DIR", File(context.noBackupFilesDir, "user").path, true)
        val error = nativeStart(definitions.path.toByteArray())?.decodeToString()
        started = error == null
        return error
    }

    fun evaluate(
        expression: String,
        degrees: Boolean = false,
        exact: Boolean = false,
        precision: Int = 15,
        milliseconds: Int = 2000,
    ): Answer {
        val parts = nativeEvaluate(expression.toByteArray(), degrees, exact, precision, milliseconds)
            .map { it.decodeToString() }
        return Answer(Status.entries[parts[0].toInt()], parts[1], parts[2], parts[3])
    }

    /** For [QalcBackend]. Like [evaluate], only call it from inside [post]. */
    val solver = QalcBackend.Solver { expression, exact ->
        val answer = evaluate(expression, exact = exact, precision = 20)
        arrayOf(answer.status.ordinal.toString(), answer.result, answer.messages)
    }

    fun cancel() {
        if (started) nativeCancel()
    }

    private external fun nativeStart(directory: ByteArray): ByteArray?
    private external fun nativeEvaluate(
        expression: ByteArray, degrees: Boolean, exact: Boolean, precision: Int, milliseconds: Int,
    ): Array<ByteArray>
    private external fun nativeCancel()
}
