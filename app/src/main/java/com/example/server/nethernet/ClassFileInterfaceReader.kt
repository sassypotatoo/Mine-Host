package com.example.server.nethernet

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

data class DeclaredMethod(
    val name: String,
    val descriptor: String,
    val accessFlags: Int,
) {
    val isStatic: Boolean get() = accessFlags and ACC_STATIC != 0
    val isNative: Boolean get() = accessFlags and ACC_NATIVE != 0

    private companion object {
        const val ACC_STATIC = 0x0008
        const val ACC_NATIVE = 0x0100
    }
}

data class JarInterfaceFacts(
    val presentClasses: Set<String>,
    val declaredMethods: Map<String, List<DeclaredMethod>>,
    val geyserDetected: Boolean,
)

/**
 * Minimal JVM class-file reader used to verify that a server/plugin JAR carries the
 * `tel.schich.libdatachannel` JNI interface declared by a shipped manifest. Only the
 * constant pool, class name and field/method declarations are parsed; method bodies and
 * annotations are skipped.
 */
object ClassFileInterfaceReader {
    private const val DATA_CHANNEL_PREFIX = "tel/schich/libdatachannel/"
    private const val GEYSER_PREFIX = "org/geysermc/geyser/"
    private val NESTED_JAR_PREFIXES = listOf("META-INF/jars/", "META-INF/jarjar/")

    fun readJar(jar: File): JarInterfaceFacts {
        val present = linkedSetOf<String>()
        val methods = linkedMapOf<String, MutableList<DeclaredMethod>>()
        var geyser = false
        ZipFile(jar).use { zip ->
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (entry.isDirectory) continue
                val name = entry.name
                if (name.startsWith(DATA_CHANNEL_PREFIX) && name.endsWith(".class")) {
                    val bytes = zip.getInputStream(entry).use { it.readBytes() }
                    val info = parseClass(bytes)
                    val className = info?.className ?: name.removeSuffix(".class")
                    present += className
                    if (info != null && info.methods.isNotEmpty()) {
                        methods.getOrPut(className) { mutableListOf() }.addAll(info.methods)
                    }
                } else if (name.startsWith(GEYSER_PREFIX) && name.endsWith(".class")) {
                    geyser = true
                } else if (NESTED_JAR_PREFIXES.any { name.startsWith(it) } && name.endsWith(".jar")) {
                    val bytes = zip.getInputStream(entry).use { it.readBytes() }
                    scanNestedJar(bytes, present, methods, 2)?.let { nestedGeyser -> if (nestedGeyser) geyser = true }
                }
            }
        }
        return JarInterfaceFacts(present, methods, geyser)
    }

    private fun scanNestedJar(
        bytes: ByteArray,
        present: MutableSet<String>,
        methods: MutableMap<String, MutableList<DeclaredMethod>>,
        depth: Int,
    ): Boolean? {
        if (depth < 0) return null
        var geyser = false
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.isDirectory) continue
                val name = entry.name
                if (name.startsWith(DATA_CHANNEL_PREFIX) && name.endsWith(".class")) {
                    val classBytes = zip.readBytes()
                    val info = parseClass(classBytes)
                    val className = info?.className ?: name.removeSuffix(".class")
                    present += className
                    if (info != null && info.methods.isNotEmpty()) {
                        methods.getOrPut(className) { mutableListOf() }.addAll(info.methods)
                    }
                } else if (name.startsWith(GEYSER_PREFIX) && name.endsWith(".class")) {
                    geyser = true
                } else if (NESTED_JAR_PREFIXES.any { name.startsWith(it) } && name.endsWith(".jar")) {
                    val nested = zip.readBytes()
                    if (scanNestedJar(nested, present, methods, depth - 1) == true) geyser = true
                }
            }
        }
        return geyser
    }

    data class ParsedClass(val className: String, val methods: List<DeclaredMethod>)

    fun parseClass(bytes: ByteArray): ParsedClass? {
        return try {
            val input = DataInputStream(ByteArrayInputStream(bytes))
            if (input.readInt() != 0xCAFEBABE.toInt()) return null
            input.readUnsignedShort() // minor
            input.readUnsignedShort() // major
            val cpCount = input.readUnsignedShort()
            val utf8 = HashMap<Int, String>()
            val classNames = HashMap<Int, Int>()

            var index = 1
            while (index < cpCount) {
                when (val tag = input.readUnsignedByte()) {
                    1 -> {
                        val length = input.readUnsignedShort()
                        val raw = ByteArray(length)
                        input.readFully(raw)
                        utf8[index] = String(raw, Charsets.UTF_8)
                    }
                    7 -> classNames[index] = input.readUnsignedShort()
                    3, 4, 9, 10, 11, 12, 17, 18 -> input.skipFully(4)
                    5, 6 -> {
                        input.skipFully(8)
                        index++
                    }
                    8, 16, 19, 20 -> input.skipFully(2)
                    15 -> input.skipFully(3)
                    else -> return null
                }
                index++
            }

            input.skipFully(2) // access_flags
            val thisClass = input.readUnsignedShort()
            val className = classNames[thisClass]?.let { utf8[it] } ?: return null
            input.skipFully(2) // super_class
            val ifaceCount = input.readUnsignedShort()
            input.skipFully(ifaceCount.toLong() * 2)

            val fieldCount = input.readUnsignedShort()
            repeat(fieldCount) { skipMember(input) }

            val methodCount = input.readUnsignedShort()
            val methods = ArrayList<DeclaredMethod>(methodCount)
            repeat(methodCount) {
                val access = input.readUnsignedShort()
                val name = utf8[input.readUnsignedShort()] ?: ""
                val descriptor = utf8[input.readUnsignedShort()] ?: ""
                val attrCount = input.readUnsignedShort()
                repeat(attrCount) { skipAttribute(input) }
                methods += DeclaredMethod(name, descriptor, access)
            }
            ParsedClass(className, methods)
        } catch (_: Exception) {
            null
        }
    }

    private fun skipMember(input: DataInputStream) {
        input.skipFully(6) // access_flags, name_index, descriptor_index
        val attrCount = input.readUnsignedShort()
        repeat(attrCount) { skipAttribute(input) }
    }

    private fun skipAttribute(input: DataInputStream) {
        input.skipFully(2) // attribute_name_index
        val length = input.readInt().toLong() and 0xFFFFFFFFL
        input.skipFully(length)
    }

    private fun DataInputStream.skipFully(count: Long) {
        var remaining = count
        while (remaining > 0) {
            val skipped = skip(remaining)
            if (skipped <= 0) {
                if (read() < 0) throw java.io.EOFException()
                remaining -= 1
            } else {
                remaining -= skipped
            }
        }
    }
}
