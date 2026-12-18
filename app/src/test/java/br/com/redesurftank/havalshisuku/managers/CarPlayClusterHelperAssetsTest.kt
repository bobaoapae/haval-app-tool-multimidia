package br.com.redesurftank.havalshisuku.managers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

/** The shipped helper libraries must be the ones built from the sources in the tree (build.sh). */
class CarPlayClusterHelperAssetsTest {
    private val root = generateSequence(File("").absoluteFile) { it.parentFile }
        .first { File(it, "scripts/carplay-cluster-helper").isDirectory }
    private val assets = File(root, "app/src/main/assets/carplay_cluster")
    private val sources = File(root, "scripts/carplay-cluster-helper")

    private fun sha(bytes: ByteArray) =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 0xff) }

    @Test fun librariesMatchTheirSources() {
        val sums = File(assets, "SHA256SUMS").readLines().filter { it.isNotBlank() }
            .associate { it.split(Regex("\\s+")).let { p -> p[1] to p[0] } }
        assertEquals(4, sums.size)
        for ((name, want) in sums) {
            val actual = if (name.endsWith(".c")) {
                sha(File(sources, name).readText().replace("\r\n", "\n").toByteArray())
            } else {
                sha(File(assets, name).readBytes())
            }
            assertEquals("$name: run scripts/carplay-cluster-helper/build.sh", want, actual)
        }
    }

    @Test fun mountScriptHasUnixLineEndings() {
        val script = File(assets, "carplay-cluster-mount.sh").readText()
        assertTrue(script.startsWith("#!/system/bin/sh\n"))
        assertTrue('\r' !in script)
    }

    @Test fun barHeightBecomesVideoLines() {
        assertEquals(41, CarPlayClusterHelperManager.videoInset(60))
        assertEquals(0, CarPlayClusterHelperManager.videoInset(20)) // the view already ends there
        assertEquals(0, CarPlayClusterHelperManager.videoInset(0))
    }

    @Test fun configCarriesTheInsets() {
        val config = CarPlayClusterHelperManager.config(60)
        assertTrue("main_safe_bottom=60\n" in config)
        assertTrue("stage=3\n" in config)
        assertTrue(config.lines().filter { it.isNotEmpty() }.all { Regex("[a-z_]+=\\S+").matches(it) })
        assertTrue(CarPlayClusterHelperManager.SAFE_SIDE * 2 < 1600)
    }
}
