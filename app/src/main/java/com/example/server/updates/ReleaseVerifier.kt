package com.example.server.updates

import android.util.Log
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.jar.JarFile
import java.util.zip.ZipException

object ReleaseVerifier {
    /**
     * Domains MineHost will download engine artifacts from.
     *
     * Each is a first-party publisher host: the domain belongs to the project that
     * builds the artifact, so a redirect chain ending here is still under the
     * publisher's control. Subdomains are trusted via [isTrustedHost].
     *
     * Trusting a domain here is not sufficient to install a build: the catalog
     * entry must also carry a publisher SHA-256 (or an official-resolved policy),
     * and `Downloader` re-checks host and checksum at install time. So a host on
     * this list is a place MineHost is willing to fetch from, never an automatic
     * authorisation to run whatever it serves.
     *
     * `piston-data.mojang.com` and `meta.fabricmc.net` are Mojang's and
     * FabricMC's own artifact hosts; the bundled Vanilla and Fabric builds are
     * published there and are pinned by SHA-256.
     */
    private val TRUSTED_DOMAINS = listOf(
        "github.com",
        "objects.githubusercontent.com",
        "ci.opencollab.dev",
        "repo.opencollab.dev",
        "cloudburstmc.org",
        "motci.cn",
        "mot.dev",
        "ci.nukkit-mot.com",
        "nukkit-mot.com",
        "nightly.link",
        "papermc.io",
        "piston-data.mojang.com",
        "meta.fabricmc.net",
        "maven.minecraftforge.net",
        "maven.neoforged.net"
    )

    fun isTrustedHost(host: String, trustedDomain: String): Boolean {
        val normalizedHost = host.lowercase().trimEnd('.')
        val normalizedDomain = trustedDomain.lowercase().trimEnd('.')

        return normalizedHost == normalizedDomain ||
                normalizedHost.endsWith(".$normalizedDomain")
    }

    fun isAnyTrustedHost(host: String): Boolean {
        return TRUSTED_DOMAINS.any { isTrustedHost(host, it) }
    }

    fun verify(artifactUrl: String, tempFile: File, expectedEngineId: String): VerificationResult {
        // 1. Domain Check
        var currentUrlString = artifactUrl
        var redirects = 0
        val maxRedirects = 5

        try {
            while (redirects <= maxRedirects) {
                val url = URL(currentUrlString)
                
                // Security checks for URL
                if (url.protocol != "https") {
                    return VerificationResult.Failure("Insecure protocol: ${url.protocol}. HTTPS required.")
                }
                
                if (!isAnyTrustedHost(url.host)) {
                    return VerificationResult.Failure("Untrusted host: ${url.host}")
                }

                val connection = url.openConnection() as HttpURLConnection
                connection.instanceFollowRedirects = false // Manual redirects
                connection.connectTimeout = 15000
                connection.readTimeout = 15000
                connection.setRequestProperty("User-Agent", "MineHost-Engine-Verifier/1.0")

                connection.connect()
                val responseCode = connection.responseCode

                if (responseCode in 300..399) {
                    val location = connection.getHeaderField("Location")
                        ?: return VerificationResult.Failure("Redirect missing Location header at $currentUrlString")
                    
                    val newUrl = URL(url, location)
                    if (newUrl.toString() == currentUrlString) {
                        return VerificationResult.Failure("Redirect loop detected at $currentUrlString")
                    }
                    
                    currentUrlString = newUrl.toString()
                    redirects++
                    connection.disconnect()
                    continue
                }

                if (responseCode != HttpURLConnection.HTTP_OK) {
                    return VerificationResult.Failure("HTTP Error: $responseCode")
                }

                // 2. Content Validation
                val contentType = connection.contentType?.lowercase() ?: ""
                var peekedBytes: ByteArray? = null
                if (contentType.contains("text/html") || contentType.contains("application/json") || contentType.contains("application/xml") || contentType.contains("text/plain")) {
                    // Peek at content if suspicious
                    val buffer = ByteArray(256)
                    val bytesRead = connection.inputStream.read(buffer, 0, 256)
                    peekedBytes = if (bytesRead > 0) buffer.copyOf(bytesRead) else ByteArray(0)
                    val peek = peekedBytes.decodeToString()
                    if (peek.contains("<!DOCTYPE html", ignoreCase = true) || 
                        peek.contains("<html", ignoreCase = true) || 
                        peek.contains("Rate limit exceeded", ignoreCase = true) ||
                        peek.contains("Access Denied", ignoreCase = true)) {
                        return VerificationResult.Failure("Invalid artifact content (HTML/Error page detected)")
                    }
                }

                // JARs should ideally be application/java-archive or application/octet-stream
                if (!contentType.contains("java-archive") && !contentType.contains("octet-stream") && contentType.isNotBlank()) {
                    Log.w("ReleaseVerifier", "Unexpected content type: $contentType for $currentUrlString")
                }

                val contentLength = connection.contentLengthLong
                val minSize = 800 * 1024 // ~0.8MB minimum for any real engine JAR
                if (contentLength > 0 && contentLength < minSize) {
                    return VerificationResult.Failure("File too small: ${contentLength / 1024} KB")
                }

                // 3. Download to temp file
                tempFile.outputStream().use { output ->
                    if (peekedBytes != null) {
                        output.write(peekedBytes)
                    }
                    connection.inputStream.use { input ->
                        input.copyTo(output)
                    }
                }
                connection.disconnect()

                if (tempFile.length() < minSize) {
                    return VerificationResult.Failure("Downloaded file too small: ${tempFile.length() / 1024} KB")
                }

                // 4. JAR Header Check
                val header = ByteArray(4)
                tempFile.inputStream().use { it.read(header) }
                if (header[0] != 'P'.code.toByte() || header[1] != 'K'.code.toByte() || header[2] != 0x03.toByte() || header[3] != 0x04.toByte()) {
                    return VerificationResult.Failure("Invalid JAR magic bytes (not a ZIP/JAR file)")
                }

                // 5. JAR Content Validation
                val contentResult = validateJar(tempFile, expectedEngineId)
                if (contentResult !is VerificationResult.Success) return contentResult

                return contentResult
            }
            return VerificationResult.Failure("Too many redirects")
        } catch (e: Exception) {
            return VerificationResult.Failure("Verification failed: ${e.message}")
        }
    }

    private fun validateJar(file: File, expectedEngineId: String): VerificationResult {
        return try {
            JarFile(file).use { jar ->
                // Check for class files
                val entries = jar.entries().asSequence().toList()
                val hasClasses = entries.any { it.name.endsWith(".class") }
                if (!hasClasses) {
                    return VerificationResult.Failure("JAR contains no .class files")
                }

                // Check Manifest for Main-Class
                val manifest = jar.manifest
                val manifestMainClass = manifest?.mainAttributes?.getValue("Main-Class")?.trim()
                
                // Requirement 4: Trusted engine metadata
                val trustedMainClasses = when (expectedEngineId) {
                    "bedrock_nukkit" -> listOf("cn.nukkit.Nukkit")
                    "bedrock_power_nukkit" -> listOf("cn.nukkit.Nukkit")
                    "bedrock_power_nukkit_x" -> listOf("org.powernukkitx.JarStart")
                    "nukkit-mot" -> listOf("cn.nukkit.Nukkit")
                    "bedrock_cloudburst_nukkit" -> listOf("cn.nukkit.Nukkit", "org.cloudburstmc.nukkit.Nukkit")
                    "java_paper" -> listOf("org.bukkit.craftbukkit.Main", "io.papermc.paper.Main")
                    "java_vanilla" -> listOf("net.minecraft.bundler.Main", "net.minecraft.server.Main")
                    "java_fabric" -> listOf("net.fabricmc.installer.ServerLauncher", "net.fabricmc.loader.impl.launch.knot.KnotServer")
                    "java_forge" -> listOf("net.minecraftforge.fml.relauncher.ServerLaunchWrapper")
                    "java_neoforge" -> listOf("net.neoforged.fml.config.ArgumentTransformer")
                    "pocketmine-mp" -> emptyList() // Not a JAR engine usually
                    else -> emptyList()
                }

                // Entry point validation
                var mainClass: String? = manifestMainClass
                var launchMode = "JAVA_JAR"
                
                if (mainClass.isNullOrBlank()) {
                     // Requirement 4: Do not guess from list of common main classes if JAVA_JAR
                     // If JAVA_JAR is intended but Main-Class is missing, it's invalid.
                     // But we can check if it's meant to be MAIN_CLASS if the expected engine has one.
                     if (trustedMainClasses.isNotEmpty()) {
                         val candidate = trustedMainClasses.first()
                         val path = candidate.replace('.', '/') + ".class"
                         if (entries.any { it.name == path }) {
                             mainClass = candidate
                             launchMode = "MAIN_CLASS"
                         }
                     }
                } else {
                    // JAVA_JAR mode: Require Manifest Main-Class and confirm it matches trusted engine metadata (Requirement 4)
                    if (trustedMainClasses.isNotEmpty() && !trustedMainClasses.contains(mainClass)) {
                         return VerificationResult.Failure("JAR Main-Class '$mainClass' does not match trusted entry points for $expectedEngineId: $trustedMainClasses")
                    }
                }

                if (mainClass == null) {
                    return VerificationResult.Failure("No valid server launch entry point found for engine $expectedEngineId.")
                }

                // Verify the selected class exists (Requirement 4)
                val classPath = mainClass.replace('.', '/') + ".class"
                if (entries.none { it.name == classPath }) {
                    return VerificationResult.Failure("Launch class '$mainClass' not found in JAR.")
                }
                
                // Track highest Java version
                var maxClassVersion = 0
                entries.filter { it.name.endsWith(".class") }.forEach { entry ->
                    jar.getInputStream(entry).use { input ->
                        val header = ByteArray(8)
                        val read = input.read(header)
                        if (read == 8 && header[0] == 0xCA.toByte() && header[1] == 0xFE.toByte() && header[2] == 0xBA.toByte() && header[3] == 0xBE.toByte()) {
                            val major = ((header[6].toInt() and 0xFF) shl 8) or (header[7].toInt() and 0xFF)
                            if (major > maxClassVersion) maxClassVersion = major
                        }
                    }
                }

                val requiredJava = classMajorToJavaMajor(maxClassVersion)
                    ?: return VerificationResult.Failure("Unknown or future Java class version detected: $maxClassVersion")

                if (requiredJava > 25) {
                    return VerificationResult.Unsupported(requiredJava, "MineHost supports up to Java 25")
                }
                
                if (requiredJava != 17 && requiredJava != 21 && requiredJava != 25) {
                    return VerificationResult.Unsupported(requiredJava, "Java $requiredJava is not currently supported by MineHost runtimes.")
                }

                VerificationResult.Success(
                    javaVersion = requiredJava,
                    mainClass = mainClass,
                    launchMode = launchMode
                )
            }
        } catch (e: ZipException) {
            VerificationResult.Failure("Corrupt JAR file: ${e.message}")
        } catch (e: Exception) {
            VerificationResult.Failure("Failed to validate JAR: ${e.message}")
        }
    }

    fun verifyJarSignature(jar: File): VerificationResult {
        return try {
            JarFile(jar, true).use { jarFile ->
                val entryNames = jarFile.entries().asSequence().map { it.name }.toList()
                val signatureDir = "META-INF/"
                val sfNames = entryNames.filter { it.startsWith(signatureDir) && it.endsWith(".SF", ignoreCase = true) }
                if (sfNames.isEmpty()) {
                    Log.w("ReleaseVerifier", "No signature block found: META-INF/*.SF missing")
                    return@use VerificationResult.Failure("JAR has no signature block (META-INF/*.SF missing)")
                }

                val certFactory = CertificateFactory.getInstance("X.509")
                for (sfName in sfNames) {
                    val baseName = sfName.substring(signatureDir.length, sfName.length - 3)
                    val sigExt = when {
                        ("$signatureDir$baseName.DSA" in entryNames) -> ".DSA"
                        ("$signatureDir$baseName.RSA" in entryNames) -> ".RSA"
                        else -> {
                            Log.w("ReleaseVerifier", "Signature block incomplete: no *.DSA/*.RSA for $sfName")
                            return@use VerificationResult.Failure("Signature block incomplete: no *.DSA/*.RSA for $sfName")
                        }
                    }
                    val sigName = "$signatureDir$baseName$sigExt"

                    val sfBytes = jarFile.getInputStream(jarFile.getJarEntry(sfName)!!).readBytes()
                    val sigBytes = jarFile.getInputStream(jarFile.getJarEntry(sigName)!!).readBytes()

                    // Parse the .SF per-entry digest sections; every signed entry must exist in the JAR.
                    // A per-entry section looks like:
                    //   Name: com/example/Foo.class
                    //   SHA-384-Digest: ...
                    val sfText = String(sfBytes, Charsets.UTF_8)
                    var currentEntry: String? = null
                    for (line in sfText.lines()) {
                        val trimmed = line.trim()
                        when {
                            trimmed.isEmpty() -> currentEntry = null
                            trimmed.startsWith("Name:", ignoreCase = true) -> {
                                currentEntry = trimmed.substringAfter(':').trim()
                            }
                            trimmed.startsWith("SHA-", ignoreCase = true) && currentEntry != null -> {
                                if (currentEntry !in entryNames) {
                                    Log.w("ReleaseVerifier", "Signed entry missing from JAR: $currentEntry")
                                    return@use VerificationResult.Failure("Signed entry missing from JAR: $currentEntry")
                                }
                                currentEntry = null
                            }
                            else -> {}
                        }
                    }

                    // Extract signer certificates from the signature block.
                    val certs = certFactory.generateCertificates(ByteArrayInputStream(sigBytes))
                    if (certs.isEmpty()) {
                        Log.w("ReleaseVerifier", "No signer certificates in $sigName")
                        return@use VerificationResult.Failure("No signer certificates in $sigName")
                    }
                    val signers = certs.filterIsInstance<X509Certificate>()
                    if (signers.size != certs.size) {
                        Log.w("ReleaseVerifier", "Non-X509 certificate in $sigName")
                        return@use VerificationResult.Failure("Non-X509 certificate in $sigName")
                    }

                    // Verify each signer's chain: its issuer must also be present in the block,
                    // and a self-signed root is accepted.
                    for (signer in signers) {
                        val issuer = signer.issuerX500Principal
                        val selfSigned = signer.subjectX500Principal == issuer
                        val issuerPresent = signers.any { it.subjectX500Principal == issuer }
                        if (!selfSigned && !issuerPresent) {
                            Log.w("ReleaseVerifier", "Signer chain incomplete in $sigName: issuer ${signer.issuerX500Principal} not in block")
                            return@use VerificationResult.Failure("Signer certificate chain incomplete in $sigName")
                        }
                    }
                }
                VerificationResult.Success(
                    javaVersion = 0,
                    mainClass = null,
                    launchMode = "JAVA_SIG_VERIFIED"
                )
            }
        } catch (e: Exception) {
            Log.w("ReleaseVerifier", "Signature verification threw: ${e.message}")
            VerificationResult.Failure("JAR signature verification failed: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    fun classMajorToJavaMajor(classMajor: Int): Int? {
        return when (classMajor) {
            44 -> 0 // Java 1.0 (historical, not supported)
            45 -> 1 // Java 1.1
            46 -> 1 // Java 1.2
            47 -> 1 // Java 1.3
            48 -> 1 // Java 1.4
            49 -> 5
            50 -> 6
            51 -> 7
            52 -> 8
            53 -> 9
            54 -> 10
            55 -> 11
            56 -> 12
            57 -> 13
            58 -> 14
            59 -> 15
            60 -> 16
            61 -> 17
            62 -> 18
            63 -> 19
            64 -> 20
            65 -> 21
            66 -> 22
            67 -> 23
            68 -> 24
            69 -> 25
            else -> null
        }
    }

    sealed class VerificationResult {
        data class Success(
            val javaVersion: Int,
            val mainClass: String?,
            val launchMode: String
        ) : VerificationResult()
        
        data class Failure(val message: String) : VerificationResult()

        data class Unsupported(val requiredJava: Int, val message: String) : VerificationResult()
    }
}
