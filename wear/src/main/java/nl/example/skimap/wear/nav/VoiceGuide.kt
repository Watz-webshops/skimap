package nl.example.skimap.wear.nav

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.speech.tts.TextToSpeech
import nl.example.skimap.shared.Announcement
import nl.example.skimap.shared.Turn
import nl.example.skimap.wear.R
import java.util.Locale

/**
 * Meldt beslispunten. Met een verbonden headset: stem. Zonder headset of zonder
 * beschikbare stem: alleen haptiek, zodat de watch niet op de piste zit te praten.
 */
class VoiceGuide(private val context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val vibrator = context.getSystemService(Vibrator::class.java)
    private var ttsReady = false
    private val tts: TextToSpeech = TextToSpeech(context) { status ->
        if (status == TextToSpeech.SUCCESS) {
            val r = ttsLanguageResult()
            ttsReady = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED
        }
    }
    private val attrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
    private var focus: AudioFocusRequest? = null

    private fun ttsLanguageResult(): Int {
        tts.setAudioAttributes(attrs)
        return tts.setLanguage(Locale.getDefault())
    }

    fun textFor(a: Announcement): String = when (a) {
        is Announcement.Far -> context.getString(R.string.say_far, a.distanceM, context.getString(turnRes(a.turn)))
        is Announcement.Now -> context.getString(R.string.say_now, context.getString(turnRes(a.turn)))
        Announcement.OffRoute -> context.getString(R.string.say_off_route)
        Announcement.Arrived -> context.getString(R.string.say_arrived)
    }

    fun announce(a: Announcement) {
        vibrate(a)
        if (ttsReady && headsetConnected()) speak(textFor(a))
    }

    fun shutdown() {
        focus?.let { audio.abandonAudioFocusRequest(it) }
        tts.shutdown()
    }

    fun headsetConnected(): Boolean = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
        when (it.type) {
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> true
            else -> false
        }
    }

    private fun speak(text: String) {
        // Muziek tijdelijk zachter, niet stoppen.
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attrs).build()
        focus = req
        audio.requestAudioFocus(req)
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "nav")
    }

    private fun vibrate(a: Announcement) {
        vibrator.vibrate(VibrationEffect.createWaveform(HapticPatterns.forAnnouncement(a), -1))
    }

    private fun turnRes(t: Turn) = when (t) {
        Turn.STRAIGHT -> R.string.turn_straight
        Turn.SLIGHT_LEFT -> R.string.turn_slight_left
        Turn.LEFT -> R.string.turn_left
        Turn.SHARP_LEFT -> R.string.turn_sharp_left
        Turn.SLIGHT_RIGHT -> R.string.turn_slight_right
        Turn.RIGHT -> R.string.turn_right
        Turn.SHARP_RIGHT -> R.string.turn_sharp_right
    }
}
