package it.nissel.einkauf.profile

import android.content.Intent
import android.net.Uri
import androidx.benchmark.macro.junit4.BaselineProfileRule

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Zeichnet auf, welcher Code beim Start und Bedienen gebraucht wird, damit Android ihn schon bei der Installation übersetzt.
 * Aufruf über ./dev android-profile. Der Login-Link führt auf den lokalen Server.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun shopping() {
        val link = requireNotNull(InstrumentationRegistry.getArguments().getString("loginLink")) { "loginLink fehlt" }
        rule.collect(packageName = PACKAGE, includeInStartupProfile = true) {
            pressHome()
            startActivityAndWait(Intent(Intent.ACTION_VIEW, Uri.parse(link)).setPackage(PACKAGE))
            device.wait(Until.hasObject(By.desc("Neuer Einkaufzettel")), 10_000)
            killProcess()
            startActivityAndWait()
            check(device.wait(Until.hasObject(By.desc("Hinzufügen")), 10_000)) { "Kein Einkaufzettel auf dem Server" }
            val name = "Profil ${System.nanoTime()}"
            device.findObject(By.clazz("android.widget.EditText")).text = name
            device.findObject(By.desc("Hinzufügen")).click()
            device.wait(Until.hasObject(By.desc("$name: Menge erhöhen")), 5_000)
            device.findObject(By.desc("$name: Menge erhöhen")).click()
            device.findObject(By.desc("$name: Löschen")).click()
            device.waitForIdle()
        }
    }

    private companion object {
        const val PACKAGE = "it.nissel.einkauf"
    }
}
