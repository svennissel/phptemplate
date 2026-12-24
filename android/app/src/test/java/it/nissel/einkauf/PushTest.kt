package it.nissel.einkauf

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.google.firebase.messaging.RemoteMessage
import it.nissel.einkauf.sync.PushService
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config

/** Die echte App, nur mit einem WorkManager für Tests. */
class PushTestApp : EinkaufApp() {
    override fun onCreate() {
        WorkManagerTestInitHelper.initializeTestWorkManager(this)
        super.onCreate()
    }
}

/** FA-1007 */
@RunWith(AndroidJUnit4::class)
@Config(application = PushTestApp::class)
class PushTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun work() = WorkManager.getInstance(context).getWorkInfosForUniqueWork("push").get()

    @Test
    fun `Eine Nachricht stößt bei geschlossener App genau einen Abgleich an`() {
        val service = Robolectric.buildService(PushService::class.java).create().get()
        service.onMessageReceived(RemoteMessage.Builder("test").addData("type", "sync").build())
        service.onDeletedMessages()
        // Ohne Netz im Test wartet der Auftrag, der zweite ersetzt den ersten.
        assertEquals(listOf(WorkInfo.State.ENQUEUED), work().map { it.state })
    }
}
