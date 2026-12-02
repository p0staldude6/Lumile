package udf.projeto.lepramim

import android.annotation.SuppressLint
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.West
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.navigation.NavController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@SuppressLint("FlowOperatorInvokedInComposition")
@Composable
fun LidosRecentes(navController: NavController, prevTextoLido: MutableList<String>, textToSpeech: TextToSpeech){
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val ttsVolume by remember(context) {
        context.dataStore.data
            .map { it[TTS_VOLUME_KEY] ?: DEFAULT_TTS_VOLUME }
    }.collectAsState(initial = DEFAULT_TTS_VOLUME)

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
            textToSpeech.falar(label, volume = ttsVolume, utteranceId = "config")
            lastClickTime.longValue = currentTime
        }
    }

    val fonteTamanho by remember(context) {
        context.dataStore.data
            .map { it[FONTE_TAMANHO_KEY] ?: DEFAULT_FONTE_TAMANHO }
    }.collectAsState(initial = DEFAULT_FONTE_TAMANHO)
    Box(
        modifier = Modifier
            .background(Color.Black)
            .fillMaxSize()
    ){
        Button(
            onClick = {
                handlerCliqueDuplo("Botão de abrir as configurações. Toque duas vezes para abrir as configurações."){
                    scope.launch{
                        navController.navigate("config")
                    }
                }
            },
            modifier = Modifier
                .size(60.dp ,60.dp)
                .align(AbsoluteAlignment.TopRight)
                .zIndex(Float.MAX_VALUE)
                .size(48.dp),
            true,
            shape = CircleShape,
            ButtonColors(
                Color.Yellow,
                Color.Black,
                disabledContainerColor = Color.Yellow,
                disabledContentColor = Color.Black
            ),
        ) {
            Icon(
                imageVector = Icons.Default.Settings,
                "Voltar para a configurações",
                modifier = Modifier
                    .fillMaxSize(1f)
            )
        }
        Button(
            onClick = {
                handlerCliqueDuplo("Botão de voltar. Toque duas vezes para voltar para a câmera."){
                    scope.launch{
                        navController.navigate("home")
                    }
                }
            },
            modifier = Modifier
                .align(AbsoluteAlignment.TopLeft)
                .zIndex(Float.MAX_VALUE)
                //.padding(16.dp)
                .size(60.dp,60.dp),
            true,
            shape = CircleShape,
            ButtonColors(
                Color.White,
                Color.Black,
                disabledContainerColor = Color.White,
                disabledContentColor = Color.Black
            ),
            border = BorderStroke(3.dp, Color.White)
        ) {
            Icon(
                imageVector = Icons.Default.West,
                "Voltar para a câmera",
                modifier = Modifier
                    .fillMaxSize()
            )
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 70.dp, start = 8.dp, end = 8.dp, bottom = 8.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Top
        ) {
            for (i in prevTextoLido) {
                Button(
                    onClick = {
                        textToSpeech.falar(i.replace("\n", " "), volume = ttsVolume, utteranceId = "ocr-id")
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .padding(5.dp),
                    shape = RectangleShape,
                    colors = ButtonColors(
                        Color.Black,
                        Color.White,
                        Color.Black,
                        Color.White
                    )
                ) {
                    Text(
                        i,
                        color = Color.Yellow,
                        modifier = Modifier,
                        softWrap = true,
                        fontSize = (fonteTamanho).sp,
                        fontWeight = FontWeight.ExtraBold,
                        lineHeight = (fonteTamanho * 1.2).sp
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(16.dp)
                        .background(color = Color.Yellow)
                )
            }
        }
    }
    LaunchedEffect(Unit) {
        try{
            CoroutineScope(Dispatchers.Main).launch {
                var tentativa = 0
                while (tentativa < 20){
                    val status = textToSpeech.falar("Histórico aberto. Aperte no texto desejado para ouvir novamente.", volume = ttsVolume, utteranceId = "greetings")
                    if (status == TextToSpeech.SUCCESS) break

                    delay(300)
                    tentativa++
                }

            }

        }catch (e: Exception){
            println("Ocorreu um erro: $e")
        }
    }
    return
}