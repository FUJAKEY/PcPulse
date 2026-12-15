package app.pcpulse.mobile

import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import app.pcpulse.mobile.data.*
import app.pcpulse.mobile.ui.components.AppBackground
import app.pcpulse.mobile.ui.screens.*
import app.pcpulse.mobile.PairUi
import app.pcpulse.mobile.ui.theme.PcPulseTheme
import app.pcpulse.mobile.ui.theme.Palettes
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Renders the real screens with fake data (no device needed) and saves PNGs to $PCPULSE_SHOTS for visual review. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = PcPulseApp::class, sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi")
class ScreenshotTest {
    @get:Rule val rule = createComposeRule()
    private val outDir = File(System.getenv("PCPULSE_SHOTS") ?: "build/shots").apply { mkdirs() }

    private fun shot(name: String) {
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(File(outDir, "$name.png").path)
    }

    private fun sample(): Metrics = AppJson.decodeFromString("""
      {"t":"m","ts":1,"uptime":273600,
       "cpu":{"name":"AMD Ryzen 7 7800X3D 8-Core Processor","load":37.5,"mhz":4720,"tempC":58,"powerW":64,"logical":16,"physical":8,"processes":212,"threads":3120,
         "cores":[{"load":55,"mhz":4800,"tempC":57},{"load":12,"mhz":4200},{"load":71,"mhz":4900},{"load":4,"mhz":3600},{"load":30,"mhz":4700},{"load":8,"mhz":3900},{"load":90,"mhz":5000},{"load":2,"mhz":3600}]},
       "gpus":[{"name":"NVIDIA GeForce RTX 4070","vendor":"NVIDIA","load":82,"coreMhz":2610,"memMhz":10500,"tempC":71,"hotspotC":82,"vramUsedMB":7400,"vramTotalMB":12282,"powerW":182,"fanRpm":1480}],
       "ram":{"totalMB":32768,"usedMB":21400,"availMB":11368,"pct":65.3,"swapUsedMB":1200,"swapTotalMB":4096},
       "disks":[{"name":"C:","fs":"NTFS","totalGB":931,"usedGB":612,"pct":65.7,"readMBs":12.4,"writeMBs":3.1,"tempC":44},{"name":"D:","fs":"NTFS","totalGB":1863,"usedGB":1720,"pct":92.3,"readMBs":0,"writeMBs":0}],
       "net":{"downKBs":4200,"upKBs":310,"iface":"Ethernet","ip":"192.168.1.20"},
       "board":{"name":"ROG STRIX B650-A","fans":[{"n":"CPU Fan","rpm":1320},{"n":"Chassis 1","rpm":870}],"temps":[{"n":"Motherboard","c":38},{"n":"VRM","c":52}]},
       "storage":[{"name":"Samsung SSD 980 PRO","tempC":44,"lifeLeftPct":97}],
       "sensors":{"helper":true,"admin":true,"lhm":true,"hasCpuTemp":true,"hasGpu":true}}""")

    private fun hw(): Hardware = AppJson.decodeFromString("""
      {"cpu":{"name":"AMD Ryzen 7 7800X3D 8-Core Processor","manufacturer":"AuthenticAMD","cores":8,"threads":16,"maxMhz":4200,"l2KB":8192,"l3KB":98304,"socket":"AM5","virtualization":true},
       "gpus":[{"name":"NVIDIA GeForce RTX 4070","driver":"552.44","driverDate":"2024-04-16","vramMB":12282}],
       "ram":{"totalGB":32,"slots":4,"used":2,"modules":[{"slot":"DIMM_A2","manufacturer":"Kingston","part":"KF560C36-16","capGB":16,"mhz":6000,"type":"DDR5","form":"DIMM"},{"slot":"DIMM_B2","manufacturer":"Kingston","part":"KF560C36-16","capGB":16,"mhz":6000,"type":"DDR5","form":"DIMM"}]},
       "disks":[{"model":"Samsung SSD 980 PRO 1TB","media":"SSD","bus":"NVMe","sizeGB":1000,"health":"healthy","firmware":"5B2QGXA7"},{"model":"WDC WD20EZAZ","media":"HDD","bus":"SATA","sizeGB":2000,"health":"healthy","rpm":5400}],
       "monitors":[{"name":"DELL U2723QE","manufacturer":"Dell","serial":"ABC123","year":2023,"week":14,"diagonalIn":27.0,"widthCm":60,"heightCm":34,"native":{"w":3840,"h":2160,"hz":60},"current":{"w":3840,"h":2160,"hz":60,"primary":true},"bitDepth":10,"hdr":true,"minHz":24,"maxHz":60,"aspect":"16:9"}],
       "os":{"caption":"Microsoft Windows 11 Pro","version":"10.0.22631","build":"22631","arch":"64-bit","host":"DESKTOP-PC","installDate":"2024-02-10"},
       "board":{"manufacturer":"ASUSTeK","product":"ROG STRIX B650-A GAMING WIFI","biosVendor":"AMI","biosVersion":"2611","biosDate":"2024-03-01"}}""")

    private fun procs() = listOf(
        Proc(4120, 800, "chrome.exe", 12.4, 3.2, 1480.0, 210.0, 42), Proc(4188, 800, "chrome.exe", 6.1, 1.0, 620.0, 80.0, 30),
        Proc(5120, 4, "cyberpunk2077.exe", 22.0, 78.0, 6200.0, 5800.0, 91), Proc(900, 4, "dwm.exe", 1.2, 4.1, 180.0, 40.0, 14),
        Proc(2200, 4, "Code.exe", 3.3, null, 540.0, null, 33), Proc(640, 4, "svchost.exe", 0.4, null, 24.0, null, 8),
        Proc(7000, 4, "spotify.exe", 1.8, 0.3, 310.0, 20.0, 40), Proc(7100, 4, "discord.exe", 2.5, 0.5, 420.0, 30.0, 35),
    )

    private fun fakeSession(ctrl: Controller, conn: ConnState = ConnState.ONLINE, problem: Problem? = null, withData: Boolean = true): PcSession {
        val pc = SavedPc("pc1", "DESKTOP-GAMER", listOf("192.168.1.20"), 47821, "fp", "tok", 1, "192.168.1.20")
        val s = PcSession(pc, ctrl.net.state) { }
        val m = sample()
        val hist = History(1000, List(150) { 30.0 + 25 * Math.sin(it / 9.0) }, List(150) { 60.0 + 30 * Math.sin(it / 13.0) }, List(150) { 60.0 + 5 * Math.sin(it / 20.0) }, emptyList(), emptyList(), List(150) { 3000.0 + 2500 * Math.sin(it / 7.0) }, List(150) { 300.0 + 200 * Math.sin(it / 11.0) })
        if (withData) s.seed(m, procs(), hw(), Perms(run = true), hist, conn, problem) else s.seed(null, emptyList(), null, Perms(), null, conn, problem)
        return s
    }

    private fun set(theme: String = "aurora", lang: String = "ru", content: @androidx.compose.runtime.Composable () -> Unit) {
        rule.setContent { CompositionLocalProvider(LocalLang provides lang) { PcPulseTheme(Palettes.byId(theme)) { AppBackground { content() } } } }
    }

    private fun ctrl(): Controller = ApplicationProvider.getApplicationContext<PcPulseApp>().controller

    @Test fun welcome() { set { WelcomeScreen(ctrl(), {}, {}, {}) }; shot("01_welcome") }

    @Test fun manual() { set { ManualScreen(ctrl(), {}, {}) }; shot("02_manual") }

    @Test fun mainTabs() {
        val c = ctrl(); val s = fakeSession(c)
        set { MainShell(c, s, {}, {}, {}, {}, {}) }
        shot("10_monitor")
        listOf("Задачи" to "11_tasks", "Железо" to "12_hardware", "Управление" to "13_control", "Ещё" to "14_settings").forEach { (tab, file) ->
            rule.onNodeWithContentDescription(tab).performClick(); rule.waitForIdle(); shot(file)
        }
    }

    @Test fun monitorLightAndCyber() {
        val c = ctrl(); val s = fakeSession(c)
        set("light") { MainShell(c, s, {}, {}, {}, {}, {}) }; shot("20_monitor_light")
    }

    @Test fun monitorEnglishCyber() {
        val c = ctrl(); val s = fakeSession(c)
        set("cyber", "en") { MainShell(c, s, {}, {}, {}, {}, {}) }; shot("21_monitor_cyber_en")
    }

    @Test fun offlineBanner() {
        val c = ctrl(); val s = fakeSession(c, ConnState.OFFLINE, Problem(PairFailure.DIFFERENT_SUBNET))
        c.netChanged = true
        set { MainShell(c, s, {}, {}, {}, {}, {}) }; shot("30_offline")
    }

    @Test fun pairing() {
        val c = ctrl()
        set { PairingContent(PairUi.Running(2, "192.168.1.20"), {}, {}, {}, {}, {}) }; shot("50_pair_running")
    }

    @Test fun pairingFailed() {
        val net = NetSnapshot(NetKind.WIFI, false, "10.0.0.14", 24)
        set { PairingContent(PairUi.Failed(PairException(PairFailure.DIFFERENT_SUBNET), net, listOf("192.168.1.20", "192.168.56.1"), true), {}, {}, {}, {}, {}) }; shot("51_pair_failed")
    }

    @Test fun pairingOk() {
        val pc = SavedPc("pc1", "DESKTOP-GAMER", listOf("192.168.1.20"), 47821, "fp", "tok")
        set("emerald") { PairingContent(PairUi.Success(pc), {}, {}, {}, {}, {}) }; shot("52_pair_ok")
    }

    @Test fun about() { set { AboutScreen {} }; shot("40_about") }
    @Test fun diag() { val c = ctrl(); set { DiagScreen(c) {} }; shot("41_diag") }
}
