package dev.distillpod.android

import android.app.Service
import android.content.pm.ServiceInfo
import dev.distillpod.android.ai.SignInService
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class SignInServiceTest {
    @Test @Config(sdk = [36])
    fun `a start delivered after cancellation promotes then stops and cannot restart itself`() {
        val controller = Robolectric.buildService(SignInService::class.java).create()
        try {
            val service = controller.get()
            val intent = SignInService.intent(service, 42)
            assertEquals(Service.START_NOT_STICKY, service.onStartCommand(intent, 0, 1))
            assertEquals(ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE, service.foregroundServiceType)
            assertEquals("Sign-in", service.getSystemService(android.app.NotificationManager::class.java)
                .getNotificationChannel(shadowOf(service).lastForegroundNotification.channelId).name.toString())
            assertTrue(shadowOf(service).isStoppedBySelf)
        } finally { controller.destroy() }
    }
}
