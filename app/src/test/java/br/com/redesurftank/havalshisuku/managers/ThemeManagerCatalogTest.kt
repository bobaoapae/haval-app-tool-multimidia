package br.com.redesurftank.havalshisuku.managers

import br.com.redesurftank.havalshisuku.models.ThemeMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeManagerCatalogTest {
    @Test
    fun `default catalog uses upstream preview contract v1 release branch`() {
        assertEquals(
            "https://github.com/bobaoapae/haval-app-tool-multimidia/tree/" +
                "preview/cluster-widgets/Themes/v1.0",
            ThemeManager.THEME_REPO_URL
        )
    }

    @Test
    fun `legacy Sport catalog stays separate from contract v1 catalog`() {
        assertEquals(
            "https://github.com/bobaoapae/haval-app-tool-multimidia/tree/" +
                "preview/cluster-widgets/Themes",
            ThemeManager.TRUSTED_LEGACY_SPORT_REPO_URL
        )

        val sport = legacySportMetadata("SportRed", "Sport Colors")
        assertTrue(ThemeManager.isTrustedLegacySportCatalogEntry(sport))
        assertEquals(
            ThemeManager.TRUSTED_LEGACY_SPORT_REPO_URL,
            ThemeManager.defaultRepositoryUrlFor(sport)
        )
    }

    @Test
    fun `legacy Sport allowlist rejects renamed repackaged or unrelated themes`() {
        assertTrue(
            ThemeManager.isTrustedLegacySportCatalogEntry(
                legacySportMetadata("SportRedLite", "Sport Colors Leve")
            )
        )
        assertFalse(
            ThemeManager.isTrustedLegacySportCatalogEntry(
                legacySportMetadata("SportRed", "Sport Colors").copy(version = "0.16.45")
            )
        )
        assertFalse(
            ThemeManager.isTrustedLegacySportCatalogEntry(
                legacySportMetadata("SportRed", "Sport Colors").copy(contractVersion = "v1.0")
            )
        )
        assertFalse(
            ThemeManager.isTrustedLegacySportCatalogEntry(
                legacySportMetadata("OtherSport", "Sport Colors")
            )
        )
    }

    @Test
    fun `contract theme downloads remain on contract v1 repository`() {
        val minimalist = ThemeMetadata(
            name = "Minimalist",
            description = "",
            version = "1.0.1",
            thumbnailUrl = "thumbnail.png",
            mainFile = "app.html",
            folderName = "minimalist",
            contractVersion = "v1.0"
        )

        assertEquals(
            ThemeManager.THEME_REPO_URL,
            ThemeManager.defaultRepositoryUrlFor(minimalist)
        )
    }

    @Test
    fun `thumbnails keep plain file names only`() {
        assertEquals(
            listOf("thumb-1.webp", "thumb-2.webp"),
            ThemeManager.parseThumbnailNames(" thumb-1.webp, thumb-2.webp,, ../x.png, a/b.png, a\\b.png, .hidden, thumb-1.webp")
        )
        assertEquals(5, ThemeManager.parseThumbnailNames((1..9).joinToString(",") { "$it.png" }).size)
    }

    @Test
    fun `map sides stay black unless the theme asks for soft ones`() {
        assertFalse(ThemeMetadata(name = "x", description = "", version = "1", thumbnailUrl = "").softMapSides)
        assertTrue(ThemeManager.parseSoftMapSides(" Soft "))
        listOf("", "black", "true", "softer").forEach { assertFalse(it, ThemeManager.parseSoftMapSides(it)) }
    }

    @Test
    fun `card falls back to the single thumbnail`() {
        val theme = ThemeMetadata("G20", "", "1.0.1", "thumbnail.png")
        assertEquals(listOf("thumbnail.png"), theme.previewImages)
        assertEquals(listOf("a", "b"), theme.copy(thumbnails = listOf("a", "b")).previewImages)
        assertTrue(theme.copy(thumbnailUrl = "").previewImages.isEmpty())
    }

    @Test
    fun `active theme leads even when legacy and other sports stay last`() {
        val sport = legacySportMetadata("SportRed", "Sport Colors")
        val lite = legacySportMetadata("SportRedLite", "Sport Colors Leve")
        val modern = listOf("VectorGT", "G20", "ApexGT", "minimalist", "Default").map {
            ThemeMetadata(it, "", "1.0.0", "", folderName = it)
        }
        val themes = listOf(lite, sport) + modern.reversed()
        assertEquals(modern + listOf(sport, lite), ThemeManager.orderForDisplay(themes, "VectorGT"))
        assertEquals(listOf(lite) + modern + sport, ThemeManager.orderForDisplay(themes, lite.name))
        assertEquals(listOf(modern.last()) + modern.dropLast(1) + listOf(sport, lite),
            ThemeManager.orderForDisplay(themes, "Default"))
    }

    private fun legacySportMetadata(folderName: String, name: String) = ThemeMetadata(
        name = name,
        description = "",
        version = "0.16.44",
        thumbnailUrl = "thumbnail.png",
        mainFile = "index.html",
        folderName = folderName,
        contractVersion = "legacy"
    )

    @Test
    fun `installed Sport themes without a contract are still marked deprecated`() {
        val installed = ThemeMetadata("Sport Colors", "", "0.16.44", "", folderName = "SportRed", isLocal = true)
        val lite = ThemeMetadata("Sport Colors Leve", "", "0.16.40", "", folderName = "sportredlite", isLocal = true)
        assertTrue(ThemeManager.isDeprecatedTheme(installed))
        assertTrue(ThemeManager.isDeprecatedTheme(lite))
        assertFalse(ThemeManager.isDeprecatedTheme(ThemeMetadata("G20", "", "1.0.1", "", folderName = "G20")))
        assertFalse(ThemeManager.isDeprecatedTheme(ThemeMetadata("My Theme", "", "1.0.0", "", folderName = "SportRed")))
    }
}
