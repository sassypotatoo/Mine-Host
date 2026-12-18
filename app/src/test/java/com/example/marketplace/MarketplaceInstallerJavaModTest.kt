package com.example.marketplace

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import io.mockk.every
import io.mockk.mockk
import com.example.data.OperationResult
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.File
import java.io.FileOutputStream
import java.util.jar.JarEntry
import java.util.jar.JarOutputStream
import java.util.jar.Manifest

/**
 * Tests for JAVA_MOD signature gating in [MarketplaceInstaller.installJavaMod].
 *
 * These tests exercise the marketplace install path for a Java Edition mod: after the
 * downloaded jar passes the catalog SHA-256 check (inside [withDownloadedItem]), the installer
 * must call [ReleaseVerifier.verifyJarSignature] and fail the install when the jar is unsigned
 * or has an incomplete signature block.
 *
 * Runs under Robolectric because [ReleaseVerifier] touches Android's `Log` API and because
 * [MarketplaceInstaller] is constructed with an Android [Context]. CI-only — no local SDK.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class MarketplaceInstallerJavaModTest {

    private lateinit var tempDir: File
    private lateinit var context: android.content.Context
    private lateinit var http: OkHttpClient

    @Before
    fun setUp() {
        tempDir = File(System.getProperty("java.io.tmpdir"), "marketplace-installer-javamod-${System.currentTimeMillis()}").apply { mkdirs() }
        context = mockk(relaxed = true)
        http = mockk(relaxed = true)
    }

    @Test
    fun unsignedJavaModFailsInstallation() {
        val jar = buildJar(mapOf("com/example/Mod.class" to classBytes("Mod")))
        // The installer downloads a ZIP archive that contains exactly one .jar at its root.
        val wrapper = zipOf(jar)
        val item = javaModItem(wrapper)
        val installer = MarketplaceInstaller(context, http)

        // The download returns the unsigned archive bytes.
        every { http.newCall(any()).execute() } returns okResponse(wrapper.readBytes())

        val request = requestContext(serverRoot = tempDir)
        val result = installer.install(item, catalogOf(item), request)

        assertFalse("Unsigned Java mod must not install", result is MarketplaceInstaller.Result.Success)
        assertTrue("Unsigned Java mod must fail because its signature is not trusted",
            result is MarketplaceInstaller.Result.Failure &&
                result.message.contains("signature is not trusted"))
    }

    @Test
    fun signedJavaModInstallsSuccessfully() {
        val jar = buildJar(mapOf("com/example/Mod.class" to classBytes("Mod")))
        signJar(jar)
        val wrapper = zipOf(jar)
        val item = javaModItem(wrapper)
        val installer = MarketplaceInstaller(context, http)

        // The download returns the signed archive bytes.
        every { http.newCall(any()).execute() } returns okResponse(wrapper.readBytes())

        val request = requestContext(serverRoot = tempDir)
        val result = installer.install(item, catalogOf(item), request)

        assertTrue("Signed Java mod must install: $result", result is MarketplaceInstaller.Result.Success)
    }

    /* ---------------------------------------------------------------- fixtures */

    private fun javaModItem(archive: File): MarketplaceItem {
        val sha = sha256(archive)
        return MarketplaceItem(
            itemId = "test-java-mod",
            category = MarketplaceCategory.JAVA_MOD,
            name = "Test Mod",
            author = "Test Author",
            license = "MIT",
            description = "A test java mod",
            version = "1.0",
            downloadUrl = "https://example.com/mod.jar",
            sha256 = sha,
            fileSize = archive.length(),
            seedValue = null,
            worldType = null,
            compatibility = mapOf("java_paper" to com.example.plugins.EngineCompatibility(
                engineId = "java_paper",
                state = com.example.plugins.CompatibilityState.COMPATIBLE,
                engineVersionRange = "1.20.1",
                minecraftVersionRange = "1.20.1",
                javaRange = "17",
                reason = null,
            )),
            minecraftVersions = listOf("1.20.1"),
            dependencies = emptyList(),
            conflicts = emptyList(),
            previewImages = emptyList(),
            installationInstructions = "Drop into mods/",
            manifestPath = null,
        )
    }

    private fun catalogOf(item: MarketplaceItem): MarketplaceCatalog =
        MarketplaceCatalog(schemaVersion = 2, revision = "r1", generatedAt = null, items = listOf(item))

    private fun requestContext(serverRoot: File): MarketplaceInstaller.RequestContext =
        MarketplaceInstaller.RequestContext(
            serverUuid = serverRoot.name,
            engineId = "java_paper",
            engineVersionId = "java_paper_1_20_1",
            minecraftVersion = "1.20.1",
            javaVersion = 17,
            serverRoot = serverRoot,
            createBackup = { reason -> OperationResult(true, "backed up") },
            serverStopped = true,
        )

    /** Wraps a JAR in a ZIP archive whose sole entry is that JAR at the root. */
    private fun zipOf(jar: File): File {
        val wrapper = File(tempDir, "wrapper-${jar.name}")
        java.util.zip.ZipOutputStream(FileOutputStream(wrapper)).use { zos ->
            zos.putNextEntry(java.util.zip.ZipEntry(jar.name))
            zos.write(jar.readBytes())
            zos.closeEntry()
        }
        return wrapper
    }

    /** Builds a JAR from `name -> bytes` entries, including an auto manifest. */
    private fun buildJar(entries: Map<String, ByteArray>): File {
        val jar = File(tempDir, "${entries.keys.first().replace('/', '_')}-${System.currentTimeMillis()}.jar")
        // The Manifest constructor argument already writes META-INF/MANIFEST.MF as the
        // first entry; writing it again here would throw "duplicate entry".
        JarOutputStream(FileOutputStream(jar), Manifest()).use { jos ->
            for ((name, bytes) in entries) {
                jos.putNextEntry(JarEntry(name))
                jos.write(bytes)
                jos.closeEntry()
            }
        }
        return jar
    }

    private fun classBytes(simpleName: String): ByteArray =
        byteArrayOf(
            0xCA.toByte(), 0xFE.toByte(), 0xBA.toByte(), 0xBE.toByte(), // magic
            0x00, 0x2D, // minor version 45
            0x00, 0x2B, // major version 51 (Java 7)
            0x00, 0x01 // constant pool count = 1
        )

    private fun okResponse(bodyBytes: ByteArray): okhttp3.Response {
        val body = bodyBytes.toResponseBody("application/java-archive".toMediaType())
        return okhttp3.Response.Builder()
            .request(okhttp3.Request.Builder().url("https://example.com/mod.jar").build())
            .code(200)
            .protocol(okhttp3.Protocol.HTTP_1_1)
            .message("OK")
            .body(body)
            .build()
    }

    private fun sha256(file: File): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** Signs `jar` with a freshly generated self-signed keystore using jarsigner. */
    private fun signJar(jar: File) {
        val keystore = File(tempDir, "signing-${System.currentTimeMillis()}.jks")
        val alias = "modsign"
        // No -keypass: the default PKCS12 keystore type does not support a key password
        // that differs from the store password (keytool silently ignores it, and jarsigner
        // then cannot recover the private key). One password protects both.
        runProcess(
            "keytool",
            "-genkeypair",
            "-alias", alias,
            "-keystore", keystore.absolutePath,
            "-storepass", "teststore",
            "-dname", "CN=Mod Test, O=Test",
            "-keyalg", "RSA",
            "-keysize", "2048",
            "-validity", "365",
        )
        // No -signedjar: jarsigner signs the jar in place (it rejects -signedjar when
        // the output path equals the input path).
        runProcess(
            "jarsigner",
            "-keystore", keystore.absolutePath,
            "-storepass", "teststore",
            jar.absolutePath,
            alias,
        )
    }

    private fun runProcess(vararg args: String) {
        val process = ProcessBuilder(*args).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText()
        process.waitFor()
        if (process.exitValue() != 0) {
            throw IllegalStateException(
                "Command ${args.joinToString(" ")} exited with code ${process.exitValue()}: $output"
            )
        }
    }
}
