package com.acfinder

import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PermissionInfo
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RemoteAppTest {
    @get:Rule val folder = TemporaryFolder()
    private val app get() = RuntimeEnvironment.getApplication()

    /** Just enough of a .dex file to hold strings; a long one needs a two-byte length. */
    private fun dex(vararg strings: String): ByteArray {
        val table = 0x70
        val data = ByteArrayOutputStream()
        val offsets = strings.map { s ->
            (table + 4 * strings.size + data.size()).also {
                if (s.length < 128) data.write(s.length) else { data.write(s.length and 0x7f or 0x80); data.write(s.length shr 7) }
                data.write(s.toByteArray()); data.write(0)
            }
        }
        val out = ByteBuffer.allocate(table + 4 * strings.size + data.size()).order(ByteOrder.LITTLE_ENDIAN)
        out.put("dex\n035\u0000".toByteArray())
        out.putInt(0x38, strings.size).putInt(0x3c, table)
        out.position(table)
        offsets.forEach(out::putInt)
        out.put(data.toByteArray())
        return out.array()
    }

    private fun install(name: String, apk: File) = shadowOf(app.packageManager).installPackage(PackageInfo().apply {
        packageName = name
        versionName = "9.1"
        requestedPermissions = arrayOf("android.permission.TRANSMIT_IR", "maker.permission.IR_LEARN")
        requestedPermissionsFlags = intArrayOf(PackageInfo.REQUESTED_PERMISSION_GRANTED, PackageInfo.REQUESTED_PERMISSION_GRANTED)
        applicationInfo = ApplicationInfo().apply { packageName = name; sourceDir = apk.path; flags = ApplicationInfo.FLAG_SYSTEM }
    })

    @Test fun readsEveryString() {
        val strings = arrayOf("", "Landroid/irself/IrSelfLearningManager;", "x".repeat(300), "last")
        assertEquals(strings.toList(), dexStrings(dex(*strings)).toList())
        assertEquals(emptyList<String>(), dexStrings(ByteArray(10)).toList())
    }

    @Test fun listsPermissionsAndInfraredNames() {
        val apk = folder.newFile("remote.apk")
        ZipOutputStream(apk.outputStream()).use {
            it.putNextEntry(ZipEntry("classes.dex"))
            it.write(dex("Landroid/irself/IrSelfLearningManager;", "startLearning", "ir_learn=on", "unrelated", "first_time"))
        }
        install("maker.remote", apk)
        shadowOf(app.packageManager).addPermissionInfo(PermissionInfo().apply {
            name = "android.permission.TRANSMIT_IR"
            packageName = "android"
            @Suppress("DEPRECATION")
            protectionLevel = PermissionInfo.PROTECTION_NORMAL
        })
        val text = describeRemoteApps(app, listOf("maker.remote"))
        for (line in listOf("system app", "permission android.permission.TRANSMIT_IR: normal", "permission maker.permission.IR_LEARN: not defined", "code: Landroid/irself/IrSelfLearningManager;", "code: startLearning", "code: ir_learn=on", "Apps that can send IR: maker.remote")) {
            assertTrue("$line missing in\n$text", text.contains(line))
        }
        assertFalse(text, text.contains("unrelated") || text.contains("first_time"))
    }

    @Test fun survivesAMissingAppAndAnUnreadableFile() {
        assertTrue(describeRemoteApps(app, listOf("no.such.app")).contains("none of no.such.app"))
        install("broken.remote", File("/no/such.apk"))
        assertTrue(describeRemoteApps(app, listOf("broken.remote")).contains("- stopped:"))
    }
}
