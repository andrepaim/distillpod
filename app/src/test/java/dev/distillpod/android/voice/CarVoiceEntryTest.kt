package dev.distillpod.android.voice

import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.Signature
import android.content.pm.SigningInfo
import androidx.car.app.HostInfo
import androidx.car.app.media.model.MediaPlaybackTemplate
import androidx.car.app.model.MessageTemplate
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@androidx.annotation.OptIn(androidx.car.app.annotations.ExperimentalCarApi::class)
@RunWith(RobolectricTestRunner::class)
class CarVoiceEntryTest {
    @Test fun `release validator trusts the Android Auto signing certificate and rejects an impostor`() {
        val service = Robolectric.buildService(VoiceCarService::class.java).create().get()
        val info = service.applicationInfo
        val flags = info.flags
        val validator = try {
            info.flags = flags and ApplicationInfo.FLAG_DEBUGGABLE.inv()
            service.createHostValidator()
        } finally {
            info.flags = flags
        }
        val androidAuto = "com.google.android.projection.gearhead"
        val signingDigest = "fdb00c43dbde8b51cb312aa81d3b5fa17713adb94b28f598d77f8eb89daceedf"
        assertTrue(signingDigest in validator.allowedHosts[androidAuto].orEmpty())

        val otherUid = android.os.Process.myUid() + 1
        shadowOf(service.packageManager).installPackage(PackageInfo().apply {
            packageName = androidAuto
            applicationInfo = ApplicationInfo().apply { uid = otherUid }
            signingInfo = SigningInfo().also {
                shadowOf(it).setSignatures(arrayOf(Signature("untrusted".toByteArray())))
            }
        })
        assertFalse(validator.isValidHost(HostInfo(androidAuto, otherUid)))
    }

    @Test fun `no episode selected offers Library without starting the native player`() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        var opened = false
        val template = carPlaybackTemplate(context, false, {}, { opened = true })
        assertTrue(template is MessageTemplate)
        assertFalse((template as MessageTemplate).isLoading)
        val library = template.header!!.endHeaderActions.single { it.title.toString() == "Library" }
        library.onClickDelegate!!.sendClick(object : androidx.car.app.OnDoneCallback {})
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertTrue(opened)
    }

    @Test fun `templated player exposes Ask in its header`() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        var asked = false
        val template = carPlaybackTemplate(context, true, { asked = true }, {}) as MediaPlaybackTemplate
        val ask = template.header!!.endHeaderActions.single { it.title.toString() == "Ask" }
        assertNotNull(ask.icon)
        ask.onClickDelegate!!.sendClick(object : androidx.car.app.OnDoneCallback {})
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertTrue(asked)
    }
    @Test fun `templated player retains access to podcast library`() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val template = carPlaybackTemplate(context, true, {}, {}) as MediaPlaybackTemplate
        assertTrue(template.header!!.endHeaderActions.any { it.title.toString() == "Library" })
    }
    @Test fun `unbound host cannot silently fall back to phone microphone`() {
        assertFalse(CarVoiceEntry().open())
    }
    @Test fun `destroying an old car session cannot unregister the replacement`() {
        val entry = CarVoiceEntry()
        var first = 0; var second = 0
        val old = entry.attach { first++ }
        val current = entry.attach { second++ }
        old.close()
        assertTrue(entry.open()); assertEquals(0,first); assertEquals(1,second)
        current.close(); assertFalse(entry.open())
    }
    @Test fun `host launch failure returns unsupported`() {
        val entry = CarVoiceEntry()
        entry.attach { error("Host rejected app") }
        assertFalse(entry.open())
    }
    @Test fun `projected microphone implementation is packaged`() {
        Class.forName("androidx.car.app.media.ProjectedCarAudioRecord")
    }
}
