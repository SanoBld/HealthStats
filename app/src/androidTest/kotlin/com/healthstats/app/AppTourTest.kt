package com.healthstats.app

import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import com.healthstats.app.data.local.SettingsStore.Keys
import com.healthstats.app.data.local.ThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import leakcanary.LeakAssertions
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Walks through the whole app on a real Android system, with data in Health Connect, in portrait and
 * landscape, and takes a picture of each screen. Fails on a crash, a missing screen or a memory leak.
 */
@RunWith(AndroidJUnit4::class)
class AppTourTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(instrumentation)
    private val app = ApplicationProvider.getApplicationContext<HealthStatsApp>()
    private val shots = File(app.getExternalFilesDir(null), "shots").apply { mkdirs() }
    private var count = 0

    private fun shell(cmd: String) = device.executeShellCommand(cmd)

    private fun shot(name: String) {
        device.waitForIdle(1500)
        Thread.sleep(900)
        count++
        device.takeScreenshot(File(shots, "%02d-%s.png".format(count, name)))
    }

    private fun tag(id: String): BySelector = By.res(id)

    private fun find(selector: BySelector, timeout: Long = 10_000): UiObject2 {
        var found = device.wait(Until.findObject(selector), timeout)
        if (found == null) {
            // A slow emulator can show "... isn't responding" for the system itself: close it and look again
            device.findObject(By.res("android", "aerr_wait"))?.let {
                Log.e("AppTour", "system dialog closed: " + device.findObject(By.res("android", "alertTitle"))?.text)
                it.click()
                found = device.wait(Until.findObject(selector), timeout)
            }
        }
        if (found == null) {
            device.takeScreenshot(File(shots, "99-missing.png"))
            val visible = device.findObjects(By.textContains("")).mapNotNull { it.text }.take(25)
            Log.e("AppTour", "Not found: $selector, in ${device.currentPackageName}, texts: $visible")
        }
        assertNotNull("Not found: $selector", found)
        return found!!
    }

    private fun click(selector: BySelector) {
        // The screen can be redrawn (or still be sliding) between finding and tapping: look again, a few times
        for (attempt in 1..5) {
            try {
                find(selector).click()
                break
            } catch (e: StaleObjectException) {
                if (attempt == 5) throw e
                Thread.sleep(1500)
            }
        }
        device.waitForIdle(1500)
        Thread.sleep(400)
    }

    private fun scroll(list: String, times: Int = 1, direction: Direction = Direction.DOWN) {
        repeat(times) {
            val o = device.findObject(tag(list)) ?: return
            o.setGestureMargin(device.displayWidth / 8)
            // false: the end is reached, one more pull would drag the sheet or page itself
            val more = o.scroll(direction, 0.7f)
            Thread.sleep(500)
            if (!more && list == "share_sheet") return
        }
    }

    private fun back() {
        device.pressBack()
        device.waitForIdle(1500)
        Thread.sleep(600)
    }

    private fun text(id: Int): String = localized().getString(id)

    private fun localized(): android.content.Context {
        val config = android.content.res.Configuration(app.resources.configuration)
        config.setLocale(java.util.Locale.FRANCE)
        return app.createConfigurationContext(config)
    }

    private fun tab(id: Int) {
        // Bottom bar item or rail item, found by its label or icon description
        val label = text(id)
        val selector = if (device.wait(Until.hasObject(By.desc(label)), 5000)) By.desc(label) else By.text(label)
        click(selector)
        Thread.sleep(700)
    }

    private fun prepare() {
        val permissions = app.packageManager.getPackageInfo(app.packageName, android.content.pm.PackageManager.GET_PERMISSIONS)
            .requestedPermissions.orEmpty()
        permissions.filter { it.startsWith("android.permission.health.") || it.endsWith("POST_NOTIFICATIONS") }
            .forEach { shell("pm grant ${app.packageName} $it") }
        if (Build.VERSION.SDK_INT >= 33) shell("cmd locale set-app-locales ${app.packageName} --user 0 --locales fr-FR")
        runBlocking {
            Seed.write(app)
            val s = app.container.settings
            s.set(Keys.ONBOARDED, true)
            s.set(Keys.NAME, "Alex")
            s.set(Keys.HEIGHT, 178)
            s.set(Keys.DYNAMIC, false)
            app.container.repository.init()
            app.container.repository.refreshStatus()
            app.container.repository.syncAndWait()
            val state = app.container.repository.state.value
            assertTrue("sync error: ${state.error}", state.error == null)
            assertTrue("no workouts read", state.workouts.isNotEmpty())
            assertTrue("no days read", state.days.isNotEmpty())
            assertTrue("no blood pressure read", state.metrics.extra["blood_pressure"].orEmpty().isNotEmpty())
            assertTrue("no nutrition read", state.metrics.extra["energy_in"].orEmpty().isNotEmpty())
        }
    }

    private fun launch() {
        val intent = app.packageManager.getLaunchIntentForPackage(app.packageName)!!
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK)
        app.startActivity(intent)
        find(tag("home_list"), 30_000)
    }

    @Test
    fun tour() {
        device.setOrientationNatural()
        prepare()
        launch()

        // Summary
        shot("resume")
        click(tag("share_day"))
        find(tag("share_preview"), 40_000); shot("partage-journee")
        back()
        scroll("home_list"); shot("resume-2")
        scroll("home_list", 2); shot("resume-3")
        scroll("home_list", 5, Direction.UP)

        // Activities, a workout, its map and the share sheet
        tab(R.string.nav_activities); shot("activites")
        click(By.textContains("Footing au parc"))
        find(tag("route_map"))
        Thread.sleep(6000) // map squares come from the internet
        shot("seance-carte")
        scroll("detail_list"); shot("seance-graphiques")
        scroll("detail_list", 3); shot("seance-fin")
        click(tag("share"))
        find(tag("share_preview"), 40_000); shot("partage-story")
        scroll("share_sheet", 1); shot("partage-options")
        click(tag("data_hr"))
        click(tag("hide_ends"))
        click(tag("bg_DarkMap"))
        click(tag("format_Portrait"))
        // Only as far up as we went down: pulling further would close the sheet
        scroll("share_sheet", 1, Direction.UP)
        Thread.sleep(8000)
        shot("partage-carte-sombre")
        scroll("share_sheet", 3)
        if (Build.VERSION.SDK_INT >= 29) click(tag("share_save"))
        shot("partage-enregistre")
        back()
        back()

        // Landscape
        tab(R.string.nav_home)
        device.setOrientationLeft()
        Thread.sleep(2500)
        shot("paysage-resume")
        scroll("home_list", 2); shot("paysage-resume-2")
        tab(R.string.nav_activities); shot("paysage-activites")
        click(By.textContains("Footing au parc"))
        find(tag("route_map"))
        Thread.sleep(5000)
        shot("paysage-seance")
        click(tag("share"))
        find(tag("share_preview"), 40_000); shot("paysage-partage")
        back(); back()
        tab(R.string.nav_browse); shot("paysage-parcourir")
        tab(R.string.nav_charts); shot("paysage-graphiques")
        tab(R.string.nav_settings); shot("paysage-reglages")
        device.setOrientationNatural()
        Thread.sleep(2000)

        // Dark theme, floating bar
        runBlocking {
            app.container.settings.set(Keys.THEME, ThemeMode.Dark.ordinal)
            app.container.settings.set(Keys.NAV_STYLE, "floating")
            app.container.settings.flow.first()
        }
        tab(R.string.nav_home); shot("sombre-resume")
        tab(R.string.nav_browse); shot("sombre-parcourir")
        runBlocking {
            app.container.settings.set(Keys.THEME, ThemeMode.System.ordinal)
            app.container.settings.set(Keys.NAV_STYLE, "classic")
            app.container.settings.flow.first()
        }

        // Browse every family of data, then two detail pages
        tab(R.string.nav_browse); shot("parcourir")
        scroll("browse_list"); shot("parcourir-2")
        scroll("browse_list", 3); shot("parcourir-3")
        scroll("browse_list", 8, Direction.UP)
        click(tag("metric_steps")); shot("detail-pas")
        click(tag("favorite")); back()
        scroll("browse_list", 2)
        device.findObject(tag("metric_blood_pressure"))?.let { it.click(); shot("detail-tension"); back() }
        scroll("browse_list", 2)
        device.findObject(tag("metric_weight"))?.let { it.click(); shot("detail-poids"); back() }

        // Trends
        tab(R.string.nav_charts); shot("graphiques")

        // Settings
        tab(R.string.nav_home)
        click(tag("open_settings")); shot("reglages")
        click(tag("cat_appearance")); shot("reglages-apparence"); back()
        click(tag("cat_android")); shot("reglages-android"); back()
        click(tag("cat_data")); shot("reglages-donnees")
        scroll("settings_list", 2); shot("reglages-acces"); back()
        for (cat in listOf("profile", "goals", "home", "charts", "general", "intervals", "updates", "about")) {
            scroll("settings_list")
            if (device.findObject(tag("cat_$cat")) == null) scroll("settings_list", 3, Direction.UP)
            click(tag("cat_$cat"))
            Thread.sleep(700)
            if (cat == "profile" || cat == "updates" || cat == "about") shot("reglages-$cat")
            back()
        }
        back()

        // Closed and opened again: the saved data is there at once
        launch()
        shot("relance")

        device.unfreezeRotation()
        LeakAssertions.assertNoLeaks()
    }
}
