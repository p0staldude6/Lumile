package udf.projeto.lepramim

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.navigation.NavController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

// Extensão para o DataStore
val Context.dataStore by preferencesDataStore(name = "configuracoes_usuario")

val FONTE_TAMANHO_KEY = floatPreferencesKey("fonte_tamanho")
val TTS_VELOCIDADE_KEY = floatPreferencesKey("tts_velocidade")
val TTS_VOLUME_KEY = floatPreferencesKey("tts_volume")

const val DEFAULT_FONTE_TAMANHO = 23f
const val DEFAULT_TTS_VELOCIDADE = 1f
const val DEFAULT_TTS_VOLUME = 1f

@SuppressLint("FlowOperatorInvokedInComposition")
@Composable
fun ConfigsVisual(navController: NavController, textToSpeech: TextToSpeech) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Leitura dos valores do DataStore
    val fonteTamanho by remember(context) {
        context.dataStore.data
            .map { it[FONTE_TAMANHO_KEY] ?: DEFAULT_FONTE_TAMANHO }
    }.collectAsState(initial = DEFAULT_FONTE_TAMANHO)

    val ttsVelocidade by remember(context) {
        context.dataStore.data
            .map { it[TTS_VELOCIDADE_KEY] ?: DEFAULT_TTS_VELOCIDADE }
    }.collectAsState(initial = DEFAULT_TTS_VELOCIDADE)

    val ttsVolume by remember(context) {
        context.dataStore.data
            .map { it[TTS_VOLUME_KEY] ?: DEFAULT_TTS_VOLUME }
    }.collectAsState(initial = DEFAULT_TTS_VOLUME)

    // Estados locais para edição antes de salvar
    val localFonteTamanho = remember { mutableStateOf(DEFAULT_FONTE_TAMANHO) }
    val localTtsVelocidade = remember { mutableStateOf(DEFAULT_TTS_VELOCIDADE) }
    val localTtsVolume = remember { mutableStateOf(DEFAULT_TTS_VOLUME) }

    // Sincroniza estados locais quando os dados carregarem do DataStore pela primeira vez
    LaunchedEffect(fonteTamanho, ttsVelocidade, ttsVolume) {
        localFonteTamanho.value = fonteTamanho
        localTtsVelocidade.value = ttsVelocidade
        localTtsVolume.value = ttsVolume
    }

    // Função auxiliar para lidar com o clique duplo e narração
    val lastClickTime = remember { mutableLongStateOf(0L) }
    val doubleClickThreshold = 5000L // Tempo máximo entre toques em ms

    fun handlerCliqueDuplo(label: String, action: () -> Unit) {
        val currentTime = System.currentTimeMillis()
        if (currentTime - lastClickTime.longValue < doubleClickThreshold) {
            // Segundo clique: Executa a ação
            context.vibrar(100)
            action()
            lastClickTime.longValue = 0L
        } else {
            // Primeiro clique: Narra a função
            context.vibrar(50)
            textToSpeech.falar(label, volume = localTtsVolume.value, utteranceId = "config")
            lastClickTime.longValue = currentTime
        }
    }

    // Cores de Alto Contraste
    val corPrimaria = Color.Yellow
    val corFundo = Color.Black
    val corTexto = Color.White

    val horizontal = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(corFundo)
            .padding(16.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(if (horizontal) 16.dp else 32.dp)
        ) {
            Text(
                text = "CONFIGURAÇÕES",
                color = corPrimaria,
                fontSize = (fonteTamanho + 4).sp,
                fontWeight = FontWeight.ExtraBold,
                lineHeight = (fonteTamanho + 10).sp
            )

            // Controle: Tamanho da Fonte
            ConfigItem(label = "TAMANHO DO TEXTO: ${localFonteTamanho.value.toInt()}", corTexto, localFonteTamanho.value) {
                Slider(
                    value = localFonteTamanho.value,
                    onValueChange = { localFonteTamanho.value = it },
                    valueRange = 18f..40f,
                    colors = SliderDefaults.colors(thumbColor = corPrimaria, activeTrackColor = corPrimaria, inactiveTrackColor = Color.DarkGray)
                )
            }

            // Controle: Velocidade da Voz
            ConfigItem(label = "VELOCIDADE DA VOZ: ${"%.1f".format(localTtsVelocidade.value)}", corTexto, localFonteTamanho.value) {
                Slider(
                    value = localTtsVelocidade.value,
                    onValueChange = { localTtsVelocidade.value = it },
                    valueRange = 0.5f..2.0f,
                    colors = SliderDefaults.colors(thumbColor = corPrimaria, activeTrackColor = corPrimaria, inactiveTrackColor = Color.DarkGray)
                )
            }

            // Controle: Volume da Voz
            ConfigItem(label = "VOLUME DA VOZ: ${(localTtsVolume.value * 100).toInt()}%", corTexto, localFonteTamanho.value) {
                Slider(
                    value = localTtsVolume.value,
                    onValueChange = { localTtsVolume.value = it },
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(thumbColor = corPrimaria, activeTrackColor = corPrimaria, inactiveTrackColor = Color.DarkGray)
                )
            }

            // Botões de Ação: Salvar e Voltar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Button(
                    onClick = {
                        handlerCliqueDuplo("Botão Voltar. Toque duas vezes para sair sem salvar.") {
                        navController.navigate("home")
                    } },
                    modifier = Modifier.weight(1f).heightIn(min = if (horizontal) 60.dp else 80.dp).border(4.dp, corPrimaria),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent)
                ) {
                    Text(
                        "VOLTAR",
                        color = corPrimaria,
                        fontSize = localFonteTamanho.value.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = localFonteTamanho.value.sp
                    )
                }

                Button(
                    onClick = {
                        handlerCliqueDuplo("Botão Salvar. Toque duas vezes para aplicar as configurações.") {
                            scope.launch {
                                context.dataStore.edit {
                                    it[FONTE_TAMANHO_KEY] = localFonteTamanho.value
                                    it[TTS_VELOCIDADE_KEY] = localTtsVelocidade.value
                                    it[TTS_VOLUME_KEY] = localTtsVolume.value
                                }
                                navController.navigate("home")
                            }
                        }
                    },
                    modifier = Modifier.weight(1f).heightIn(min = if (horizontal) 60.dp else 80.dp).border(4.dp, corPrimaria),
                    shape = RectangleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = corPrimaria)
                ) {
                    Text(
                        "SALVAR",
                        color = corFundo,
                        fontSize = localFonteTamanho.value.sp,
                        lineHeight = localFonteTamanho.value.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            // Botão de Reset com Alto Contraste
            Button(
                onClick = {
                    handlerCliqueDuplo("Botão Restaurar Padrões. Toque duas vezes para resetar tudo.") {
                        scope.launch {
                            context.dataStore.edit {
                                it[FONTE_TAMANHO_KEY] = DEFAULT_FONTE_TAMANHO
                                it[TTS_VELOCIDADE_KEY] = DEFAULT_TTS_VELOCIDADE
                                it[TTS_VOLUME_KEY] = DEFAULT_TTS_VOLUME
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = if (horizontal) 60.dp else 80.dp).border(4.dp, corPrimaria),
                colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent)
            ) {
                Text(
                    "RESTAURAR PADRÕES",
                    color = corPrimaria,
                    fontSize = localFonteTamanho.value.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = localFonteTamanho.value.sp
                )
            }
        }
    }
    LaunchedEffect(Unit) {
        try{
            CoroutineScope(Dispatchers.Main).launch {
                var tentativa = 0
                while (tentativa < 20){
                    val status = textToSpeech.falar("Tela de configurações aberta.", volume = localTtsVolume.value, utteranceId = "greetings")
                    if (status == TextToSpeech.SUCCESS) break

                    delay(300)
                    tentativa++
                }

            }
        }catch (e: Exception){
            println("Ocorreu um erro: $e")
        }
    }
}

@Composable
fun ConfigItem(label: String, color: Color, fontSize: Float, control: @Composable () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            color = color,
            fontSize = fontSize.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = (fontSize * 1.2).sp
        )
        Spacer(modifier = Modifier.height(8.dp))
        control()
    }
}
