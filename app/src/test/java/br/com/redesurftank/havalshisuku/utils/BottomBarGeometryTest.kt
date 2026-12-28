package br.com.redesurftank.havalshisuku.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class BottomBarGeometryTest {

    @Test
    fun height_largeOnlyAppliesToTheModernBar() {
        assertEquals(70, BottomBarGeometry.heightDp("new", "large"))
        assertEquals(60, BottomBarGeometry.heightDp("new", "normal"))
        assertEquals(60, BottomBarGeometry.heightDp("old", "large"))
        assertEquals(60, BottomBarGeometry.heightDp(null, null))
        assertEquals(60, BottomBarGeometry.heightDp("new", "unknown"))
    }

    @Test
    fun overscan_standardBarKeepsStoredValues() {
        assertEquals(20, BottomBarGeometry.effectiveOverscanDp(20, 60))
        assertEquals(0, BottomBarGeometry.effectiveOverscanDp(0, 60))
        assertEquals(60, BottomBarGeometry.effectiveOverscanDp(20, 60, restored = true))
    }

    @Test
    fun overscan_largeBarCoversTheSameStripOfTheApp() {
        for (stored in listOf(0, 20, 45, 60)) {
            assertEquals(
                60 - BottomBarGeometry.effectiveOverscanDp(stored, 60),
                90 - BottomBarGeometry.effectiveOverscanDp(stored, 90)
            )
        }
    }

    @Test
    fun overscan_restoredAppEndsExactlyAtTheLargeBar() {
        assertEquals(90, BottomBarGeometry.effectiveOverscanDp(20, 90, restored = true))
    }

    @Test
    fun fittedBottom_endsAtTheBarOrAtTheDisplay() {
        assertEquals(650, BottomBarGeometry.fittedBottomPx(720, 70))
        assertEquals(660, BottomBarGeometry.fittedBottomPx(720, 60))
        assertEquals(720, BottomBarGeometry.fittedBottomPx(720, 0))
    }

    @Test
    fun fittedBottom_theUsersCorrectionIsOneToOne() {
        assertEquals(649, BottomBarGeometry.fittedBottomPx(720, 70, 1))
        assertEquals(630, BottomBarGeometry.fittedBottomPx(720, 70, 20))
        assertEquals(655, BottomBarGeometry.fittedBottomPx(720, 70, -5))
        assertEquals(720, BottomBarGeometry.fittedBottomPx(720, 0, 20)) // bar hidden
        val range = BottomBarGeometry.adjustRangePx(70)
        assertEquals(720, BottomBarGeometry.fittedBottomPx(720, 70, range.first))
        assertEquals(560, BottomBarGeometry.fittedBottomPx(720, 70, range.last))
        assertEquals(560, BottomBarGeometry.fittedBottomPx(720, 70, 500))
    }

    @Test
    fun systemOverscan_isZeroExceptForKeyboardAndProjections() {
        fun px(bar: Boolean = true, screen: Boolean = true, projection: Int? = null, keyboard: Boolean = false) =
            BottomBarGeometry.overscanPx(bar, screen, projection, keyboard, 70)
        assertEquals(0, px())
        assertEquals(70, px(keyboard = true))
        assertEquals(30, px(projection = 30))
        assertEquals(30, px(projection = 30, keyboard = true))
        assertEquals(0, px(bar = false, keyboard = true))
        assertEquals(0, px(screen = false, projection = 30))
    }

    private val stackList = """
        Stack id=61 bounds=[0,0][1920,650] displayId=0 userId=0
          taskId=1: com.openai.chatgpt/com.openai.chatgpt.MainActivity bounds=[0,0][1920,650] userId=0 visible=true
        Stack id=30 bounds=[0,0][1920,720] displayId=0 userId=0
         configuration={1.0 winConfig={ mBounds=Rect(0, 0 - 1920, 720) mWindowingMode=fullscreen}}
          taskId=2: app.youtube/app.youtube.Home bounds=[0,0][1920,720] userId=0 visible=false
        Stack id=0 bounds=[0,0][1920,720] displayId=0 userId=0
        Stack id=7 bounds=[0,0][1920,690] displayId=0 userId=0
          taskId=3: com.spotify.music/com.spotify.music.MainActivity bounds=[0,0][1920,690] userId=0 visible=false
        Stack id=8 bounds=[0,0][1920,720] displayId=0 userId=0
          taskId=4: com.ts.carplay.app/.CarPlayDisplayActivity bounds=[0,0][1920,720] userId=0 visible=false
        Stack id=12 bounds=[120,40][900,640] displayId=0 userId=0
          taskId=5: com.havalh6.viewer/.PopupActivity bounds=[120,40][900,640] userId=0 visible=true
        Stack id=13 bounds=[0,0][1920,400] displayId=0 userId=0
          taskId=6: com.example.half/.Main bounds=[0,0][1920,400] userId=0 visible=true
        Stack id=41 bounds=[0,0][1920,720] displayId=3 userId=0
          taskId=7: com.example.cluster/.Main bounds=[0,0][1920,720] userId=0 visible=true
    """.trimIndent()

    private fun toFit(bottom: Int) =
        BottomBarGeometry.stacksToFit(stackList, 1920, 720) { bottom.takeIf { _ -> it != "com.ts.carplay.app" } }

    @Test
    fun stacksToFit_eachAppHasItsOwnTarget() {
        val fits = BottomBarGeometry.stacksToFit(stackList, 1920, 720) {
            when (it) {
                "com.openai.chatgpt" -> 640
                "com.ts.carplay.app" -> null
                else -> 650
            }
        }
        assertEquals(mapOf(61 to 640, 30 to 650, 7 to 650), fits)
    }

    @Test
    fun stacksToFit_onlyFullWidthAppsOnTheMainDisplayWithTheWrongBottom() {
        assertEquals(mapOf(30 to 650, 7 to 650), toFit(650))
    }

    private fun front(list: String) =
        BottomBarGeometry.frontScreen(list, 1920)?.let { it.stackId to it.activity }

    @Test
    fun frontScreen_namesTheScreenOnTopSoANewOneIsNoticed() {
        val task = "taskId=9: com.android.settings/.Settings bounds=[0,0][1920,650] userId=0 visible=true"
        fun list(screen: String) = "Stack id=0 bounds=[0,0][1920,720] displayId=0 userId=0\n" +
            "Stack id=83 bounds=[0,0][1920,650] displayId=0 userId=0\n  $task " +
            "topActivity=ComponentInfo{com.android.settings/$screen}"
        assertEquals(83 to "com.android.settings/a.Settings\$Display", front(list("a.Settings\$Display")))
        assertEquals(83 to "com.android.settings/a.Sub", front(list("a.Sub")))
        assertEquals(61 to "com.openai.chatgpt", front(stackList))
    }

    @Test
    fun frontScreen_looksPastAPictureInPictureVideo() {
        val list = """
            Stack id=90 bounds=[1600,540][1888,650] displayId=0 userId=0
              taskId=8: tv.brasil.digital/.MainActivity bounds=[1600,540][1888,650] userId=0 visible=true
            Stack id=91 bounds=[0,0][1920,650] displayId=0 userId=0
              taskId=9: com.waze/com.waze.FreeMapAppActivity bounds=[0,0][1920,650] userId=0 visible=true
        """.trimIndent()
        assertEquals(91 to "com.waze", front(list))
    }

    @Test
    fun frontScreen_leavesPopupsAndOtherDisplaysAlone() {
        fun list(bounds: String, display: Int, pkg: String) =
            "Stack id=5 bounds=$bounds displayId=$display userId=0\n taskId=1: $pkg/.A bounds=$bounds visible=true"
        assertEquals(null, front(list("[120,40][900,640]", 0, "com.havalh6.viewer")))
        assertEquals(null, front(list("[0,0][1920,720]", 3, "com.example")))
    }

    @Test
    fun stacksToFit_givesTheHeightBackWhenTheBarHides() {
        assertEquals(mapOf(61 to 720, 7 to 720), toFit(720))
    }

    @Test
    fun factoryScreensKeepTheFullDisplayUntilTheUserCorrectsThem() {
        for (pkg in listOf("settings", "vehiclecenter", "energyassistant", "hvac")) {
            assertEquals(true, BottomBarGeometry.keepsFullDisplay("com.beantechs.$pkg"))
            assertEquals(false, BottomBarGeometry.keepsFullDisplay("com.beantechs.$pkg", 5))
        }
        assertEquals(false, BottomBarGeometry.keepsFullDisplay("com.waze"))
        assertEquals(655, BottomBarGeometry.bottomFor("com.beantechs.settings", 720, 60, 5))
        assertEquals(660, BottomBarGeometry.bottomFor("com.waze", 720, 60))
    }

    @Test
    fun appListEndsAtTheSamePlaceForBothBarSizes() {
        val appList = "com.beantechs.applist"
        assertEquals(false, BottomBarGeometry.keepsFullDisplay(appList))
        assertEquals(705, BottomBarGeometry.bottomFor(appList, 720, 60))
        assertEquals(705, BottomBarGeometry.bottomFor(appList, 720, 70))
        assertEquals(720, BottomBarGeometry.bottomFor(appList, 720, 0)) // bar hidden
        assertEquals(700, BottomBarGeometry.bottomFor(appList, 720, 60, 5))
        assertEquals(720, BottomBarGeometry.bottomFor(appList, 720, 60, -40))
    }

    @Test
    fun stacksToFit_neverResizesAnUntouchedFactoryScreen() {
        fun fits(bottom: Int, adjust: Int) = BottomBarGeometry.stacksToFit(
            "Stack id=4 bounds=[0,0][1920,$bottom] displayId=0 userId=0\n" +
                "  taskId=1: com.beantechs.settings/.A bounds=[0,0][1920,$bottom] userId=0 visible=true",
            1920, 720, { BottomBarGeometry.keepsFullDisplay(it, adjust) }
        ) { BottomBarGeometry.bottomFor(it, 720, 60, adjust) }
        assertEquals(emptyMap<Int, Int>(), fits(720, 0))
        assertEquals(mapOf(4 to 650), fits(720, 10))
        assertEquals(mapOf(4 to 660), fits(650, 0)) // correction set back to 0
    }
}
