package br.com.redesurftank.havalshisuku.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Test

class MainThreadStallMonitorTest {

    private fun frame(cls: String, method: String, line: Int) = StackTraceElement(cls, method, "F.kt", line)

    @Test
    fun emptyStack() {
        assertEquals("<no stack>", MainThreadStallMonitor.formatStack(emptyArray(), 5))
    }

    @Test
    fun shortensClassNamesAndJoinsInnermostFirst() {
        val frames = arrayOf(frame("java.lang.Object", "wait", -2), frame("br.com.redesurftank.havalshisuku.X", "run", 42))
        assertEquals("Object.wait:-2 < X.run:42", MainThreadStallMonitor.formatStack(frames, 5))
    }

    @Test
    fun keepsTheFirstAppFrameWhenItIsDeeperThanTheLimit() {
        val frames = arrayOf(
                frame("android.os.BinderProxy", "transactNative", -2),
                frame("android.os.BinderProxy", "transact", 1),
                frame("android.os.Handler", "dispatchMessage", 2),
                frame("br.com.redesurftank.havalshisuku.projectors.InstrumentProjector2", "dismissWarnings", 4100),
                frame("android.os.Looper", "loop", 3)
        )
        assertEquals(
                "BinderProxy.transactNative:-2 < BinderProxy.transact:1 < ... < InstrumentProjector2.dismissWarnings:4100",
                MainThreadStallMonitor.formatStack(frames, 2)
        )
    }

    @Test
    fun keepsTheCallerOfTheShellHelpers() {
        val frames = arrayOf(
                frame("libcore.io.Linux", "readBytes", -2),
                frame("java.io.BufferedReader", "readLine", 400),
                frame("br.com.redesurftank.havalshisuku.utils.ShizukuUtils", "runCommandAndGetOutputImpl", 139),
                frame("br.com.redesurftank.havalshisuku.utils.ShizukuUtils", "runCommandAndGetOutput", 54),
                frame("br.com.redesurftank.havalshisuku.managers.DisplayAppLauncher", "getStackList", 9063),
                frame("br.com.redesurftank.havalshisuku.managers.DisplayAppLauncher", "isCarPlayOnDisplay", 936),
                frame("br.com.redesurftank.havalshisuku.projectors.InstrumentProjector2", "isCarPlayInDash", 625),
                frame("android.os.Looper", "loop", 3)
        )
        assertEquals(
                "Linux.readBytes:-2 < BufferedReader.readLine:400 < ShizukuUtils.runCommandAndGetOutputImpl:139" +
                        " < ... < DisplayAppLauncher.getStackList:9063 < DisplayAppLauncher.isCarPlayOnDisplay:936" +
                        " < InstrumentProjector2.isCarPlayInDash:625",
                MainThreadStallMonitor.formatStack(frames, 3)
        )
        // Caller already inside the limit: nothing appended.
        assertEquals(
                frames.take(6).joinToString(" < ") { it.className.substringAfterLast('.') + "." + it.methodName + ":" + it.lineNumber },
                MainThreadStallMonitor.formatStack(frames, 6)
        )
    }
}
