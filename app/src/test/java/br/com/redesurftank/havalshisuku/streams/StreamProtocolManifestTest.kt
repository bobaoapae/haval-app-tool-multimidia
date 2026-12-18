package br.com.redesurftank.havalshisuku.streams

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Paths

/**
 * Clients read the hub's contract version from the manifest WITHOUT binding (`impulse.hub.api`
 * meta-data on ImpulseHubService), to tell an older Impulse apart before asking it anything. If it
 * drifted from [StreamProtocol.API_VERSION], a client would trust a number the binder contradicts.
 */
class StreamProtocolManifestTest {

    /** Line endings normalised: a Windows checkout has CRLF, CI has LF; neither may change the result. */
    private fun manifest(): String {
        for (prefix in listOf("src/main/", "app/src/main/")) {
            val path = Paths.get(prefix + "AndroidManifest.xml")
            if (Files.isRegularFile(path)) return String(Files.readAllBytes(path), Charsets.UTF_8).replace("\r\n", "\n")
        }
        throw AssertionError("Missing AndroidManifest.xml")
    }

    /** The `impulse.hub.api` value declared on the hub service, or null. */
    private fun declaredHubApi(text: String): Int? {
        val service = text.indexOf("android:name=\".streams.ImpulseHubService\"")
        if (service < 0) return null
        val end = text.indexOf("</service>", service)
        val block = text.substring(service, end)
        val m = Regex("android:name=\"impulse\\.hub\\.api\"\\s*android:value=\"(\\d+)\"").find(block)
        return m?.groupValues?.get(1)?.toInt()
    }

    @Test
    fun manifestDeclaresTheCurrentHubApi() {
        assertEquals(StreamProtocol.API_VERSION, declaredHubApi(manifest()))
    }

    @Test
    fun negativeControlCatchesADriftedDeclaration() {
        val drifted = manifest().replace(
            "android:name=\"impulse.hub.api\"\n                android:value=\"${StreamProtocol.API_VERSION}\"",
            "android:name=\"impulse.hub.api\"\n                android:value=\"${StreamProtocol.API_VERSION + 1}\"",
        )
        assertNotEquals("the mutation must have applied", manifest(), drifted)
        assertNotEquals(StreamProtocol.API_VERSION, declaredHubApi(drifted))
    }
}
