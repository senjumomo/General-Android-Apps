package com.acfinder

import android.content.Context
import android.os.Build
import android.os.IBinder
import android.os.Parcel
import android.os.Process
import java.io.File
import java.lang.reflect.InvocationTargetException
import kotlinx.coroutines.CancellationException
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

    /** A reason to expect reading to fail, if there is one. */
    val doubt: String? get() = null

    /** What was found on this phone, for sharing when it does not work. */
    val report: String

    /** Listens for one key press on a remote. */
    suspend fun read(timeoutMs: Long): ReadResult
}

/**
 * Android can only send infrared. Some Huawei and Honor phones also receive it,
 * through a class that is part of the phone's own software and not of Android:
 * IrSelfLearningManager. It is undocumented, so it is reached by name, every
 * step may fail, and [report] records what each step answered.
 */
class PhoneIrReader(
    private val context: Context,
    classNames: List<String> = CLASS_NAMES,
    findService: (String) -> IBinder? = ::systemService,
) : IrReader {
    private val setup = mutableListOf<String>()
    private var lastRead = listOf<String>()
    private val manager: Any? = classNames.firstNotNullOfOrNull(::find)

    override val available = manager != null

    /** The phone's own answer to whether it can receive IR; null if it did not say. */
    private val hasHardware: Boolean? = manager?.let { m ->
        attempt("hasIrSelfLearning") { m.javaClass.getMethod("hasIrSelfLearning").invoke(m) }
            .also { setup += "hasIrSelfLearning: $it" } as? Boolean
    }

    /**
     * The reader class answers "false" to everything both when there is no receiver
     * and when it cannot reach the service behind it, so ask for that service directly.
     */
    private val serviceReachable: Boolean = manager != null && run {
        val service = attempt("service lookup") { findService(SERVICE) } as? IBinder
        setup += "$SERVICE: " + if (service == null) "not reachable from this app"
        else "reachable, ${attempt("service name") { service.interfaceDescriptor }}, raw answer ${attempt("raw answer") { rawAnswer(service) }}"
        service != null
    }

    init {
        val group = runCatching { File("/proc/self/attr/current").readText().trim { it <= ' ' } }.getOrDefault("unknown")
        setup += "app built for SDK ${context.applicationInfo.targetSdkVersion}, security group $group"
        // Huawei's own remote app checks this before it offers to copy a remote.
        val property = attempt("property lookup") {
            Class.forName("android.os.SystemProperties").getMethod("get", String::class.java).invoke(null, "hw_mc.irda_learning_support")
        }
        setup += "hw_mc.irda_learning_support: ${(property as? String)?.ifEmpty { "not set" }}"
    }

    /** Why the reader answers "false", as far as can be told from here. */
    private val refusal: String? = when {
        hasHardware != false -> null
        serviceReachable -> "The phone's software says it has no IR receiver."
        else -> "This app can't reach the phone's IR reader."
    }

    override val doubt = refusal?.let { "$it Reading may not work." }

    override val report: String
        get() = buildString {
            appendLine("Phone: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}, ${Build.DISPLAY}")
            appendLine("IR reader: ${if (available) "found" else "not found"}")
            setup.forEach { appendLine("- $it") }
            if (lastRead.isNotEmpty()) appendLine("Last read:")
            lastRead.forEach { appendLine("- $it") }
        }.trim()

    private fun find(name: String): Any? {
        val type = try {
            Class.forName(name)
        } catch (e: Throwable) {
            setup += "$name: not on this phone"
            return null
        }
        val methods = runCatching {
            type.methods.filter { it.declaringClass == type }.map { m ->
                "${m.name}(${m.parameterTypes.joinToString { it.simpleName }}): ${m.returnType.simpleName}"
            }.sorted()
        }.getOrDefault(emptyList())
        setup += "$name: present, methods visible to apps: ${methods.ifEmpty { listOf("none") }.joinToString("; ")}"
        val instance = attempt("getDefault") { type.getMethod("getDefault").invoke(null) }
            ?: attempt("system service") { context.getSystemService("irself") }?.takeIf(type::isInstance)
        if (instance == null) setup += "could not get hold of the reader"
        return instance
    }

    private fun attempt(what: String, block: () -> Any?): Any? = try {
        block()
    } catch (e: Throwable) {
        setup += "$what: ${describe(e)}"
        null
    }

    private fun describe(e: Throwable): String {
        val cause = (e as? InvocationTargetException)?.targetException ?: e
        return "${cause.javaClass.simpleName} ${cause.message.orEmpty()}".trim()
    }

    override suspend fun read(timeoutMs: Long): ReadResult = withContext(Dispatchers.IO) {
        val reader = manager ?: return@withContext ReadResult.Failed("This phone has no IR reader.")
        val steps = mutableListOf<String>()
        fun call(name: String): Any? = try {
            reader.javaClass.getMethod(name).invoke(reader)
        } catch (e: Exception) {
            steps += "$name: ${describe(e)}"
            throw e
        }
        fun step(name: String): Any? = call(name).also { steps += "$name: $it" }
        fun release() = listOf("stopLearning", "deviceExit").forEach { runCatching { step(it) } }

        try {
            // The reader refuses to start while a session is open, including one left
            // behind by an app that closed early, so on refusal close it and retry.
            if (step("deviceInit") == false) {
                release()
                delay(RETRY_MS)
                // Its answer is only noted: starting is what counts.
                step("deviceInit")
            }
            if (step("startLearning") == false) {
                return@withContext ReadResult.Failed(
                    refusal ?: "The reader did not start. Close the phone's own remote app if it is open and try again.",
                )
            }
            var waited = 0L
            while (waited < timeoutMs) {
                delay(POLL_MS)
                waited += POLL_MS
                if (call("getLearningStatus") != true) continue
                val hz = (call("readIRFrequency") as? Number)?.toInt() ?: 0
                val pattern = call("readIRCode") as? IntArray
                val note = "signal after $waited ms: $hz Hz, ${pattern?.size ?: "no"} values"
                if (steps.last() != note) steps += note
                if (pattern != null && pattern.size >= MIN_LENGTH) {
                    return@withContext ReadResult.Got(Recording(hz, pattern))
                }
            }
            steps += "no signal in $waited ms"
            ReadResult.Nothing
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ReadResult.Failed("The phone blocked the reader: ${describe(e)}")
        } finally {
            withContext(NonCancellable) {
                release()
                lastRead = steps + ownLog()
            }
        }
    }

    /**
     * What the phone's IR classes wrote to the system log from inside this app,
     * which often names the real reason. Apps can only read their own lines.
     */
    private fun ownLog(): List<String> = runCatching {
        val process = ProcessBuilder("logcat", "-d", "-v", "tag", "-t", "300", "--pid=${Process.myPid()}")
            .redirectErrorStream(true).start()
        process.inputStream.bufferedReader().readLines()
            .filter { LOG_WORDS.containsMatchIn(it) }.distinct().takeLast(12).map { "log $it" }
    }.getOrDefault(emptyList())

    companion object {
        // The first is Huawei's name. The second was confirmed on an Honor 400 with
        // MagicOS 11; the others are guesses.
        private val CLASS_NAMES = listOf(
            "android.irself.IrSelfLearningManager",
            "com.hihonor.android.irself.IrSelfLearningManager",
            "com.hihonor.irself.IrSelfLearningManager",
            "com.huawei.android.irself.IrSelfLearningManager",
        )
        /** Asks hasIrSelfLearning (call 1) without the class in between, which hides refusals. */
        private fun rawAnswer(service: IBinder): String {
            val question = Parcel.obtain()
            val answer = Parcel.obtain()
            return try {
                question.writeInterfaceToken("android.irself.IIrSelfLearningManager")
                val understood = service.transact(1, question, answer, 0)
                "$understood " + answer.marshall().take(64).joinToString("") { "%02x".format(it) }
            } finally {
                question.recycle()
                answer.recycle()
            }
        }

        private fun systemService(name: String): IBinder? =
            Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, name) as? IBinder

        // From the decompiled class on Huawei's Mate 10 and Mate 20.
        private const val SERVICE = "SelfbuildIRService"
        private const val POLL_MS = 250L
        private const val RETRY_MS = 300L
        private const val MIN_LENGTH = 20
        private val LOG_WORDS = Regex("irself|IrSelf|ir_self|IrLearn|consumerir|infrared", RegexOption.IGNORE_CASE)
    }
}
