package com.acfinder

import android.content.Context
import android.os.Build
import java.lang.reflect.InvocationTargetException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** A signal read from a real remote: alternating pulse/gap microseconds. */
class Recording(val hz: Int, val pattern: IntArray) {
    fun encode() = "$hz:${pattern.joinToString(",")}"

    companion object {
        fun decode(text: String): Recording? = runCatching {
            val (hz, pattern) = text.split(":")
            Recording(hz.toInt(), pattern.split(",").map { it.toInt() }.toIntArray())
        }.getOrNull()
    }
}

sealed interface ReadResult {
    class Got(val recording: Recording) : ReadResult
    data object Nothing : ReadResult
    class Failed(val why: String) : ReadResult
}

interface IrReader {
    /** Whether this phone appears able to receive infrared. */
    val available: Boolean

    /** What was found on this phone, for sharing when it does not work. */
    val report: String

    /** Listens for one key press on a remote. */
    suspend fun read(timeoutMs: Long): ReadResult
}

/**
 * Android can only send infrared. Some Huawei and Honor phones also receive it,
 * through a class that is part of the phone's own software and not of Android:
 * android.irself.IrSelfLearningManager. It is undocumented, so it is reached by
 * name, every step may fail, and [report] records how far it got.
 */
class PhoneIrReader(context: Context, classNames: List<String> = CLASS_NAMES) : IrReader {
    private val notes = mutableListOf<String>()
    private val manager: Any? = classNames.firstNotNullOfOrNull { find(it, context) }

    override val available = manager != null

    override val report: String
        get() = buildString {
            appendLine("Phone: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}, ${Build.DISPLAY}")
            appendLine("IR reader: ${if (available) "found" else "not found"}")
            notes.forEach { appendLine("- $it") }
        }.trim()

    private fun find(name: String, context: Context): Any? {
        val type = try {
            Class.forName(name)
        } catch (e: Throwable) {
            notes += "$name: not on this phone"
            return null
        }
        val methods = runCatching { type.methods.filter { it.declaringClass == type }.map { it.name }.distinct().sorted() }.getOrDefault(emptyList())
        notes += "$name: present, methods visible to apps: ${methods.ifEmpty { listOf("none") }.joinToString()}"
        val instance = attempt("getDefault") { type.getMethod("getDefault").invoke(null) }
            ?: attempt("system service") { context.getSystemService("irself") }?.takeIf(type::isInstance)
        if (instance == null) notes += "could not get hold of the reader"
        return instance
    }

    private fun attempt(what: String, block: () -> Any?): Any? = try {
        block()
    } catch (e: Throwable) {
        notes += "$what: ${describe(e)}"
        null
    }

    private fun describe(e: Throwable): String {
        val cause = (e as? InvocationTargetException)?.targetException ?: e
        return "${cause.javaClass.simpleName} ${cause.message.orEmpty()}".trim()
    }

    override suspend fun read(timeoutMs: Long): ReadResult = withContext(Dispatchers.IO) {
        val reader = manager ?: return@withContext ReadResult.Failed("This phone has no IR reader.")
        fun call(name: String): Any? = reader.javaClass.getMethod(name).invoke(reader)
        try {
            if (call("deviceInit") == false) return@withContext fail("The reader did not start (deviceInit).")
            if (call("startLearning") == false) return@withContext fail("The reader did not start (startLearning).")
            try {
                var waited = 0L
                while (waited < timeoutMs) {
                    delay(POLL_MS)
                    waited += POLL_MS
                    if (call("getLearningStatus") != true) continue
                    val hz = (call("readIRFrequency") as? Number)?.toInt() ?: 0
                    val pattern = call("readIRCode") as? IntArray
                    if (pattern != null && pattern.size >= MIN_LENGTH) {
                        return@withContext ReadResult.Got(Recording(hz, pattern))
                    }
                }
                ReadResult.Nothing
            } finally {
                withContext(NonCancellable) { runCatching { call("stopLearning") } }
            }
        } catch (e: ReflectiveOperationException) {
            fail("The phone blocked the reader: ${describe(e)}")
        } catch (e: RuntimeException) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            fail("The reader failed: ${describe(e)}")
        }
    }

    private fun fail(why: String): ReadResult {
        if (why !in notes) notes += why
        return ReadResult.Failed(why)
    }

    companion object {
        // The first is known from Huawei phones. Honor renamed much of its software
        // after leaving Huawei, so the others are guesses at what it might be called.
        private val CLASS_NAMES = listOf(
            "android.irself.IrSelfLearningManager",
            "com.hihonor.android.irself.IrSelfLearningManager",
            "com.hihonor.irself.IrSelfLearningManager",
            "com.huawei.android.irself.IrSelfLearningManager",
        )
        private const val POLL_MS = 250L
        private const val MIN_LENGTH = 20
    }
}
