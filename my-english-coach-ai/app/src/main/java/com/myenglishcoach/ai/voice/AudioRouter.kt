package com.myenglishcoach.ai.voice

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import com.myenglishcoach.ai.data.AudioRoute

/**
 * AUTO laisse Android choisir (les écouteurs Bluetooth reçoivent la voix, le micro du téléphone écoute).
 * BLUETOOTH passe en mode appel, pour utiliser aussi le micro du casque.
 */
class AudioRouter(context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)

    /** Renvoie un avertissement si la sortie demandée n'est pas disponible. */
    fun apply(route: AudioRoute): String? {
        release()
        if (route == AudioRoute.AUTO) return null
        audio.mode = AudioManager.MODE_IN_COMMUNICATION
        val ok = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) applyModern(route) else applyLegacy(route)
        if (!ok) {
            release()
            return if (route == AudioRoute.BLUETOOTH) "Aucun casque Bluetooth avec micro n'est connecté. Sortie automatique utilisée." else null
        }
        return null
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.S)
    private fun applyModern(route: AudioRoute): Boolean {
        val types = if (route == AudioRoute.SPEAKER) setOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)
        else setOf(AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_BLE_HEADSET)
        val device = audio.availableCommunicationDevices.firstOrNull { it.type in types } ?: return false
        return audio.setCommunicationDevice(device)
    }

    @Suppress("DEPRECATION")
    private fun applyLegacy(route: AudioRoute): Boolean {
        if (route == AudioRoute.SPEAKER) {
            audio.isSpeakerphoneOn = true
            return true
        }
        val connected = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO }
        if (!connected || !audio.isBluetoothScoAvailableOffCall) return false
        audio.startBluetoothSco()
        audio.isBluetoothScoOn = true
        return true
    }

    @Suppress("DEPRECATION")
    fun release() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            audio.clearCommunicationDevice()
        } else {
            if (audio.isBluetoothScoOn) audio.stopBluetoothSco()
            audio.isBluetoothScoOn = false
            audio.isSpeakerphoneOn = false
        }
        audio.mode = AudioManager.MODE_NORMAL
    }
}
