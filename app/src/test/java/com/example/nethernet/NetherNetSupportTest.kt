package com.example.nethernet

import com.example.server.nethernet.ClassFileInterfaceReader
import com.example.server.nethernet.DataChannelManifestParser
import com.example.server.nethernet.NetherNetSupport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class NetherNetSupportTest {

    private val sampleManifest = """
        # generated test manifest
        iface abcdef123456
        built 2024-01-01T00:00:00Z
        source-revision deadbeef
        class tel/schich/libdatachannel/DataChannel
        method * dispatch (JLjava/lang/String;)Z instance
        native tel/schich/libdatachannel/DataChannel nativeOpen (J)V
        export Java_tel_schich_libdatachannel_DataChannel_nativeOpen
    """.trimIndent()

    @Test
    fun parsesValidManifest() {
        val manifest = DataChannelManifestParser.parse(sampleManifest)
        assertNotNull(manifest)
        manifest!!
        assertEquals("abcdef123456", manifest.iface)
        assertEquals("deadbeef", manifest.sourceRevision)
        assertEquals(setOf("tel/schich/libdatachannel/DataChannel"), manifest.classes)
        assertEquals(1, manifest.methods.size)
        assertEquals("*", manifest.methods[0].className)
        assertFalse(manifest.methods[0].isStatic)
        assertEquals(1, manifest.natives.size)
        assertEquals("nativeOpen", manifest.natives[0].name)
        assertEquals(1, manifest.exports.size)
    }

    @Test
    fun rejectsMalformedManifest() {
        assertNull(DataChannelManifestParser.parse("iface abc\nclass foo"))
        assertNull(DataChannelManifestParser.parse("iface abc\nclass foo\nmethod * x ()V maybe"))
        assertNull(DataChannelManifestParser.parse("iface abc\nclass foo\nbogus line"))
        assertNull(DataChannelManifestParser.parse(""))
    }

    @Test
    fun parsesClassMethodsAndJarEntries() {
        val jar = File.createTempFile("nether-facts", ".jar")
        try {
            writeJar(
                jar,
                mapOf(
                    "tel/schich/libdatachannel/DataChannel.class" to buildClass(
                        "tel/schich/libdatachannel/DataChannel",
                        listOf(
                            Triple(0x0001, "dispatch", "(JLjava/lang/String;)Z"),
                            Triple(0x0109, "nativeOpen", "(J)V"),
                        ),
                    ),
                ),
            )
            val facts = ClassFileInterfaceReader.readJar(jar)
            assertTrue(facts.presentClasses.contains("tel/schich/libdatachannel/DataChannel"))
            val methods = facts.declaredMethods["tel/schich/libdatachannel/DataChannel"].orEmpty()
            assertEquals(2, methods.size)
            assertTrue(methods.any { it.name == "nativeOpen" && it.isNative && it.isStatic })
            assertFalse(methods.first { it.name == "dispatch" }.isNative)
        } finally {
            jar.delete()
        }
    }

    @Test
    fun readsNestedJarEntriesAndDetectsGeyser() {
        val nested = ByteArrayOutputStream()
        ZipOutputStream(nested).use { zip ->
            zip.putNextEntry(ZipEntry("tel/schich/libdatachannel/DataChannel.class"))
            zip.write(
                buildClass(
                    "tel/schich/libdatachannel/DataChannel",
                    listOf(Triple(0x0109, "nativeOpen", "(J)V")),
                ),
            )
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("org/geysermc/geyser/GeyserPlugin.class"))
            zip.write(ByteArray(0))
            zip.closeEntry()
        }
        val jar = File.createTempFile("nether-nested", ".jar")
        try {
            ZipOutputStream(jar.outputStream()).use { zip ->
                zip.putNextEntry(ZipEntry("META-INF/jars/libdatachannel.jar"))
                zip.write(nested.toByteArray())
                zip.closeEntry()
            }
            val facts = ClassFileInterfaceReader.readJar(jar)
            assertTrue(facts.presentClasses.contains("tel/schich/libdatachannel/DataChannel"))
            assertTrue(facts.geyserDetected)
        } finally {
            jar.delete()
        }
    }

    @Test
    fun matchesManifestAgainstFacts() {
        val manifest = DataChannelManifestParser.parse(
            """
            iface abcdef123456
            class tel/schich/libdatachannel/DataChannel
            method * dispatch (JLjava/lang/String;)Z instance
            native tel/schich/libdatachannel/DataChannel nativeOpen (J)V
            """.trimIndent(),
        )!!
        val jar = File.createTempFile("match-facts", ".jar")
        try {
            writeJar(
                jar,
                mapOf(
                    "tel/schich/libdatachannel/DataChannel.class" to buildClass(
                        "tel/schich/libdatachannel/DataChannel",
                        listOf(
                            Triple(0x0001, "dispatch", "(JLjava/lang/String;)Z"),
                            Triple(0x0109, "nativeOpen", "(J)V"),
                        ),
                    ),
                ),
            )
            val facts = ClassFileInterfaceReader.readJar(jar)
            assertTrue(NetherNetSupport.matches(manifest, facts))
            assertEquals(manifest, NetherNetSupport.compatibleManifest(facts, listOf(manifest)))

            val mismatch = DataChannelManifestParser.parse(
                """
                iface 000000000000
                class tel/schich/libdatachannel/DataChannel
                native tel/schich/libdatachannel/DataChannel nativeOpen (J)V
                """.trimIndent(),
            )!!
            assertFalse(NetherNetSupport.matches(mismatch, facts))
        } finally {
            jar.delete()
        }
    }

    @Test
    fun buildsJvmArgumentsForBothTransports() {
        val nethernet = NetherNetSupport.Resolution(
            transport = NetherNetSupport.Transport.NETHERNET,
            compatibleIface = "abcdef123456",
            libraryPath = File("/data/app/lib/arm64/libdatachannel-java-abcdef123456.so"),
            warning = null,
        )
        val args = NetherNetSupport.buildJvmArguments(
            resolution = nethernet,
            nonePath = "/data/files/natives/none",
            geyserUdpPort = 19132,
            advertiseAddresses = "192.168.1.5",
        )
        assertTrue(args.contains("-Dlibdatachannel.libc=glibc"))
        assertTrue(args.contains("-Dlibdatachannel.native.datachannel-java.path=/data/app/lib/arm64/libdatachannel-java-abcdef123456.so"))
        assertTrue(args.contains("-DgeyserTransport=nethernet"))
        assertTrue(args.contains("-DgeyserUdpPort=19132"))
        assertTrue(args.contains("-DgeyserAdvertiseAddresses=192.168.1.5"))

        val raknet = NetherNetSupport.Resolution(
            transport = NetherNetSupport.Transport.RAKNET,
            compatibleIface = null,
            libraryPath = null,
            warning = "none",
        )
        val fallback = NetherNetSupport.buildJvmArguments(raknet, nonePath = "/data/files/natives/none")
        assertTrue(fallback.contains("-Dlibdatachannel.native.datachannel-java.path=/data/files/natives/none"))
        assertTrue(fallback.contains("-DgeyserTransport=raknet"))
        assertFalse(fallback.any { it.startsWith("-DgeyserUdpPort=") })
    }

    private fun writeJar(jar: File, entries: Map<String, ByteArray>) {
        ZipOutputStream(jar.outputStream()).use { zip ->
            for ((name, bytes) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
    }

    private fun buildClass(
        className: String,
        methods: List<Triple<Int, String, String>>,
    ): ByteArray {
        val cp = mutableListOf<ByteArray>()
        val out = ByteArrayOutputStream()
        val data = DataOutputStream(out)
        data.writeInt(0xCAFEBABE.toInt())
        data.writeShort(0)
        data.writeShort(52)
        // cp entries: 1=className utf8, 2=class, 3=Object utf8, 4=Object class
        addUtf8(cp, className)
        cp += classEntry(1)
        addUtf8(cp, "java/lang/Object")
        cp += classEntry(3)
        val methodIndices = methods.map { (access, name, desc) ->
            val nameIdx = cp.size + 1
            addUtf8(cp, name)
            val descIdx = cp.size + 1
            addUtf8(cp, desc)
            Triple(access, nameIdx, descIdx)
        }
        data.writeShort(cp.size + 1)
        for (entry in cp) data.write(entry)
        data.writeShort(0x0021) // public super
        data.writeShort(2) // this
        data.writeShort(4) // super
        data.writeShort(0) // interfaces
        data.writeShort(0) // fields
        data.writeShort(methodIndices.size)
        for ((access, nameIdx, descIdx) in methodIndices) {
            data.writeShort(access)
            data.writeShort(nameIdx)
            data.writeShort(descIdx)
            data.writeShort(0) // attributes
        }
        data.writeShort(0) // class attributes
        data.flush()
        return out.toByteArray()
    }

    private fun addUtf8(cp: MutableList<ByteArray>, value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        val out = ByteArrayOutputStream()
        val data = DataOutputStream(out)
        data.writeByte(1)
        data.writeShort(bytes.size)
        data.write(bytes)
        data.flush()
        cp += out.toByteArray()
    }

    private fun classEntry(nameIndex: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val data = DataOutputStream(out)
        data.writeByte(7)
        data.writeShort(nameIndex)
        data.flush()
        return out.toByteArray()
    }
}
