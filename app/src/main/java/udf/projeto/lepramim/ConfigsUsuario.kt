package udf.projeto.lepramim

import androidx.datastore.preferences.core.floatPreferencesKey

object ConfigsUsuario{
    val fonteTamanho = floatPreferencesKey("fonte_tamanho")

    val ttsVelocidade = floatPreferencesKey("tts_velocidade")

    val ttsVolume = floatPreferencesKey("tts_volume")

    const val DEFAULT_FONTE_TAMANHO = 23f

    const val DEFAULT_TTS_VELOCIDADE = 1f

    const val DEFAULT_TTS_VOLUME = 1f
}
