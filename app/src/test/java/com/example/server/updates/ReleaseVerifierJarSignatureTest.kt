package com.example.server.updates

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.util.jar.JarEntry
import java.util.jar.JarOutputStream

/**
 * Tests for [ReleaseVerifier.verifyJarSignature].
 *
 * These tests build real JAR files (some signed with the JDK's `keytool`/`jarsigner`, some not)
 * and assert that the signature gate rejects unsigned or incomplete signature blocks while
 * accepting a properly signed JAR. They run under Robolectric because [ReleaseVerifier] touches
 * Android's `Log` API.
 *
 * A JDK (keytool, jarsigner) is required at test time — provided by CI; there is no local SDK.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ReleaseVerifierJarSignatureTest {

    private lateinit var tempDir: File
    private lateinit var keystore: File
    private lateinit var keyAlias: String

    @Before
    fun setUp() {
        tempDir = File(System.getProperty("java.io.tmpdir"), "release-verifier-jar-sig-${System.currentTimeMillis()}").apply { mkdirs() }
        keystore = File(tempDir, "test-keystore.jks")
        keyAlias = "minehost-test"
        generateKeystore()
    }

    @Test
    fun unsignedJarFailsSignatureVerification() {
        val jar = buildJar(mapOf("com/example/Foo.class" to classBytes("Foo")))
        val result = ReleaseVerifier.verifyJarSignature(jar)
        assertFalse("Unsigned JAR must fail signature verification", result is ReleaseVerifier.VerificationResult.Success)
        assertTrue("Unsigned JAR must report missing signature block",
            result is ReleaseVerifier.VerificationResult.Failure &&
                result.message.contains("META-INF/*.SF"))
    }

    @Test
    fun signedJarPassesSignatureVerification() {
        val jar = buildJar(mapOf("com/example/Foo.class" to classBytes("Foo")))
        signJar(jar)
        val result = ReleaseVerifier.verifyJarSignature(jar)
        assertTrue("Signed JAR must pass signature verification: $result",
            result is ReleaseVerifier.VerificationResult.Success)
    }

    @Test
    fun jarWithIncompleteSignatureBlockFails() {
        // A JAR with a .SF file but no matching .DSA/.RSA must fail.
        val jar = File(tempDir, "incomplete.jar")
        JarOutputStream(FileOutputStream(jar), java.util.jar.Manifest()).use { jos ->
            jos.putNextEntry(JarEntry("META-INF/MANIFEST.MF"))
            jos.write("Manifest-Version: 1.0\n".toByteArray())
            jos.closeEntry()
            jos.putNextEntry(JarEntry("META-INF/example.SF"))
            jos.write("Signature-Version: 1.0\nSHA1-Digest-Manifest: abc\n\n".toByteArray())
            jos.closeEntry()
            jos.putNextEntry(JarEntry("com/example/Foo.class"))
            jos.write(classBytes("Foo"))
            jos.closeEntry()
        }
        val result = ReleaseVerifier.verifyJarSignature(jar)
        assertFalse("Incomplete signature block must fail", result is ReleaseVerifier.VerificationResult.Success)
    }

    @Test
    fun jarWithoutClassFilesFailsBeforeSignatureGate() {
        // validateJar runs before the signature gate: a JAR with no .class files fails content
        // validation, never reaching signature verification.
        val jar = File(tempDir, "noclass.jar")
        JarOutputStream(FileOutputStream(jar), java.util.jar.Manifest()).use { jos ->
            jos.putNextEntry(JarEntry("META-INF/MANIFEST.MF"))
            jos.write("Manifest-Version: 1.0\n".toByteArray())
            jos.closeEntry()
        }
        val result = ReleaseVerifier.verifyJarSignature(jar)
        assertFalse("Class-less JAR must fail", result is ReleaseVerifier.VerificationResult.Success)
    }

    /* ---------------------------------------------------------------- helpers */

    /** Builds a JAR from `name -> bytes` entries, including an auto manifest. */
    private fun buildJar(entries: Map<String, ByteArray>): File {
        val jar = File(tempDir, "${entries.keys.first().replace('/', '_')}-${System.currentTimeMillis()}.jar")
        JarOutputStream(FileOutputStream(jar), java.util.jar.Manifest()).use { jos ->
            jos.putNextEntry(JarEntry("META-INF/MANIFEST.MF"))
            jos.write("Manifest-Version: 1.0\n".toByteArray())
            jos.closeEntry()
            for ((name, bytes) in entries) {
                jos.putNextEntry(JarEntry(name))
                jos.write(bytes)
                jos.closeEntry()
            }
        }
        return jar
    }

    private fun classBytes(simpleName: String): ByteArray {
        // A minimal, valid class file for `com.example.<simpleName>` (magic + minor/major + empty
        // constant pool, no methods/fields/interfaces — enough to satisfy the .class presence check).
        return byteArrayOf(
            0xCA.toByte(), 0xFE.toByte(), 0xBA.toByte(), 0xBE.toByte(), // magic
            0x00, 0x2D, // minor version 45
            0x00, 0x2B, // major version 51 (Java 7)
            0x00, 0x01 // constant pool count = 1
        )
    }

    /** Generates a JKS keystore with a self-signed key pair for signing test JARs. */
    private fun generateKeystore() {
        runBlockingProcess(
            "keytool",
            "-genkeypair",
            "-alias", keyAlias,
            "-keystore", keystore.absolutePath,
            "-storepass", "teststore",
            "-keypass", "testkey",
            "-dname", "CN=MineHost Test, O=Test",
            "-keyalg", "RSA",
            "-keysize", "2048",
            "-validity", "365",
        )
    }

    /** Signs `jar` with the generated keystore using jarsigner (SHA256withRSA). */
    private fun signJar(jar: File) {
        runBlockingProcess(
            "jarsigner",
            "-keystore", keystore.absolutePath,
            "-storepass", "teststore",
            "-keypass", "testkey",
            "-signedjar", jar.absolutePath,
            jar.absolutePath,
            keyAlias,
        )
    }

    private fun runBlockingProcess(vararg args: String) {
        val process = ProcessBuilder(*args).redirectErrorStream(true).start()
        process.waitFor()
        if (process.exitValue() != 0) {
            throw IllegalStateException("Command ${args.joinToString(" ")} exited with code ${process.exitValue()}")
        }
    }
}
