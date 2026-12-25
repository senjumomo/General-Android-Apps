package com.acfinder

import android.Manifest.permission.TRANSMIT_IR
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.PermissionInfo
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipFile

/**
 * Describes the phone maker's own remote app, which can copy a remote when this app
 * cannot: the permissions it holds, whether this app could hold them too, and the
 * infrared-related names in its code. Everything here is open to any installed app.
 */
fun describeRemoteApps(context: Context, names: List<String> = REMOTE_APPS): String = buildString {
    val pm = context.packageManager
    val found = names.mapNotNull { name ->
        runCatching { pm.getPackageInfo(name, PackageManager.GET_PERMISSIONS or PackageManager.GET_SHARED_LIBRARY_FILES) }.getOrNull()
    }
    if (found.isEmpty()) appendLine("Phone's remote app: none of ${names.joinToString()}")
    found.forEach { app -> runCatching { describe(context, app) }.onFailure { appendLine("- stopped: $it") } }

    val installed = runCatching { pm.getInstalledPackages(PackageManager.GET_PERMISSIONS) }.getOrDefault(emptyList())
    val senders = installed
        .filter { TRANSMIT_IR in it.requestedPermissions.orEmpty() && it.packageName != context.packageName }
    appendLine("Apps that can send IR: ${senders.joinToString { it.packageName }.ifEmpty { "none visible" }}")
    val related = installed.flatMap { it.permissions.orEmpty().toList() }.filter { IR_PERMISSION.containsMatchIn(it.name) }
    appendLine("IR permissions on this phone: ${related.joinToString { "${it.name} (${level(it)})" }.ifEmpty { "none visible" }}")
}.trim()

private fun StringBuilder.describe(context: Context, app: PackageInfo) {
    val pm = context.packageManager
    val info = app.applicationInfo ?: return
    val system = if (info.flags and ApplicationInfo.FLAG_SYSTEM != 0) "system app" else "ordinary app"
    @Suppress("DEPRECATION")
    appendLine("Remote app: ${app.packageName} ${app.versionName}, $system, uid ${info.uid}, shared id ${app.sharedUserId}, SDK ${info.targetSdkVersion}")
    appendLine("- file: ${info.sourceDir}")
    appendLine("- libraries: ${info.sharedLibraryFiles.orEmpty().joinToString().ifEmpty { "none" }}")
    app.requestedPermissions.orEmpty().forEach { name ->
        val level = runCatching { level(pm.getPermissionInfo(name, 0)) }.getOrDefault("not defined on this phone")
        val theirs = pm.checkPermission(name, app.packageName) == PackageManager.PERMISSION_GRANTED
        appendLine("- permission $name: $level, ${if (theirs) "granted" else "not granted"}")
    }

    val names = sortedSetOf<String>()
    (listOf(info.sourceDir) + info.splitSourceDirs.orEmpty()).forEach { path ->
        ZipFile(File(path)).use { zip ->
            val entries = zip.entries().toList()
            appendLine("- native code: ${entries.map { it.name }.filter { it.endsWith(".so") }.joinToString().ifEmpty { "none" }}")
            val code = entries.filter { it.name.endsWith(".dex") }
            appendLine("- code files: ${code.joinToString { it.name }.ifEmpty { "none, the code is stored elsewhere" }}")
            code.forEach { entry -> names += dexStrings(zip.getInputStream(entry).readBytes()).filter { it.length <= 120 && RELATED.containsMatchIn(it) } }
        }
    }
    val (close, loose) = names.partition(IR_NAME::containsMatchIn)
    (close + loose).take(MAX_NAMES).forEach { appendLine("- code: $it") }
    if (names.size > MAX_NAMES) appendLine("- and ${names.size - MAX_NAMES} more")
}

@Suppress("DEPRECATION")
private fun level(p: PermissionInfo): String {
    val base = when (p.protectionLevel and PermissionInfo.PROTECTION_MASK_BASE) {
        PermissionInfo.PROTECTION_NORMAL -> "normal, any app may have it"
        PermissionInfo.PROTECTION_DANGEROUS -> "the user may grant it"
        else -> "reserved"
    }
    return "$base (0x${p.protectionLevel.toString(16)})"
}

/** Every string in a .dex file, which includes the names of all classes and methods it uses. */
internal fun dexStrings(dex: ByteArray): Sequence<String> = sequence {
    if (dex.size < 0x70 || String(dex, 0, 3, Charsets.US_ASCII) != "dex") return@sequence
    val ints = ByteBuffer.wrap(dex).order(ByteOrder.LITTLE_ENDIAN)
    val count = ints.getInt(0x38)
    val table = ints.getInt(0x3c)
    repeat(count) { i ->
        var start = ints.getInt(table + 4 * i)
        while (dex[start++] < 0) Unit // skips the length, stored 7 bits to a byte
        var end = start
        while (dex[end] != 0.toByte()) end++
        yield(String(dex, start, end - start, Charsets.UTF_8))
    }
}

private val REMOTE_APPS = listOf(
    "com.huawei.android.remotecontroller", // seen on a P20 Pro
    "com.hihonor.android.remotecontroller", // a guess
)
private const val MAX_NAMES = 150
private val IR_PERMISSION = Regex("""infrared|irself|self_?learn|irda|consumer_?ir|[._]ir([._]|$)""", RegexOption.IGNORE_CASE)
private val IR_NAME = Regex("""infrared|irself|self_?learn|irda|consumer_?ir|hw_mc|/dev/|/sys/|(^|[^a-z])ir_""", RegexOption.IGNORE_CASE)
private val RELATED = Regex("${IR_NAME.pattern}|learn|\\.permission\\.", RegexOption.IGNORE_CASE)
