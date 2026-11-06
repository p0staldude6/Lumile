package udf.projeto.lepramim

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import io.github.mightguy.spellcheck.symspell.common.DictionaryItem
import io.github.mightguy.spellcheck.symspell.common.Murmur3HashFunction
import io.github.mightguy.spellcheck.symspell.common.QwertyDistance
import io.github.mightguy.spellcheck.symspell.common.SpellCheckSettings
import io.github.mightguy.spellcheck.symspell.common.WeightedDamerauLevenshteinDistance
import io.github.mightguy.spellcheck.symspell.impl.InMemoryDataHolder
import io.github.mightguy.spellcheck.symspell.impl.SymSpellCheck
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import udf.projeto.lepramim.ui.theme.LePraMimTheme
import java.util.Locale



class MainActivity : ComponentActivity() {
    private fun pedirPermissao() {
        val perm = registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            if (granted) {
                //startCamera()
                println("Permissao garantida")
            }
        }.launch(
            Manifest.permission.CAMERA
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prevTextoLido =  mutableListOf("Começo")


        println("Entrando na funcao oncreate")

        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        println("Variavel camera estado criada")

        setContent {
            LePraMimTheme() {
                NavControle(prevTextoLido)
            }
        }
        println("Passou pelo setContent")
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            println("Permissao indentificada")
        } else {
            pedirPermissao()
        }
    }
}

fun carregarDicionario(context: Context, dataHolder: InMemoryDataHolder){
    context.assets.open("pt_br_dictionary.txt")
        .bufferedReader()
        .useLines {
            lines -> lines.forEach {
                line ->
                val partes = line.trim().split("\\s+".toRegex())
                if(partes.size >= 2){
                    val palavra = partes[1]
                    val freq = partes[0].toDouble()

                    dataHolder.addItem(
                        DictionaryItem(
                            palavra,
                            freq,
                            -1.0
                        )
                    )
                }
            }
        }
}

// Extension function para realizar a síntese de voz respeitando o volume definido nas configurações
fun TextToSpeech.falar(
    texto: String,
    queueMode: Int = TextToSpeech.QUEUE_FLUSH,
    volume: Float = 1f,
    utteranceId: String? = null
): Int {
    val params = Bundle().apply {
        putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume)
    }
    return speak(texto, queueMode, params, utteranceId)
}

//Criando controle de navegacao
@Composable
fun NavControle(prevTextoLido: MutableList<String>){
    val navControlador = rememberNavController()
    val context = LocalContext.current

    val ttsVolume by remember(context) {
        context.dataStore.data
            .map { it[TTS_VOLUME_KEY] ?: DEFAULT_TTS_VOLUME }
    }.collectAsState(initial = DEFAULT_TTS_VOLUME)

    //--criando config do symspell
    val config = SpellCheckSettings.builder()
        .maxEditDistance(0.5)
        .build()

    //criando dataholder e adicionando o dicionario
    val dataHolder = InMemoryDataHolder(
        config,
        Murmur3HashFunction()
    )

    carregarDicionario(context,dataHolder)

    //--declarando distancia
    val distancia = WeightedDamerauLevenshteinDistance(
        1.0,
        1.0,
        1.0,
        1.0,
        QwertyDistance()
    )

    //--criando o symspell
    val symspell = SymSpellCheck(
        dataHolder,
        distancia,
        config
    )

    //--criando tts
    val tts = rememberTextToSpeech()


    NavHost(navControlador , startDestination = "home"){
        composable("home"){
            CameraTela(navControlador, prevTextoLido, tts,symspell)
        }
        composable("recentes"){
            LidosRecentes(navControlador, prevTextoLido, tts)
        }
        composable("config") {
            ConfigsVisual(navControlador, tts)
        }
    }

    LaunchedEffect(Unit) {
        try{
            CoroutineScope(Dispatchers.Main).launch {
                var tentativa = 0
                while (tentativa < 20){
                    val status = tts.falar(
                        "Lumilê inicializado. Aponte a câmera e toque no botão no canto inferior da tela para capturar o texto.",
                        volume = ttsVolume,
                        utteranceId = "greetings"
                    )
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

fun TratarTextoParaTTS(string: String): String {
    //--A ideia da funcao eh tratar os textos para leitura, removendo quebras de linha e outros fatores que podem afetar o tts.
    //--nao usar essa funcao para substituir texto para a tela, apenas para leitura
    if(string == ""){
        return string
    }
    return string.replace("\n", "").replace(".,", ".")
}

@Composable
fun handlerCliqueDuplo(label: String, action: () -> Unit, textToSpeech: TextToSpeech, volume: Float = 1f) {
    // Função auxiliar para lidar com o clique duplo e narração
    val lastClickTime = remember { mutableLongStateOf(0L) }
    val doubleClickThreshold = 800L // Tempo máximo entre toques em ms

    val currentTime = System.currentTimeMillis()
    if (currentTime - lastClickTime.longValue < doubleClickThreshold) {
        // Segundo clique: Executa a ação
        action()
        lastClickTime.longValue = 0L
    } else {
        // Primeiro clique: Narra a função
        textToSpeech.falar(label, volume = volume, utteranceId = "config")
        lastClickTime.longValue = currentTime
    }
}

fun TratarTextoParaArmazenamento(string: String, symSpellCheck: SymSpellCheck): String{
    // Regex que captura palavras (letras/números) ou sequências de não-palavras (pontuação/espaços)
    val regex = Regex("""([\p{L}\p{N}]+)|([^\p{L}\p{N}]+)""")
    val matches = regex.findAll(string)
    val resultado = StringBuilder()

    for (match in matches) {
        val palavra = match.groups[1]?.value
        val delimitador = match.groups[2]?.value

        if (palavra != null) {
            // Busca a sugestão para a palavra em minúsculo
            val sugestao = symSpellCheck.lookup(palavra.lowercase())
                .firstOrNull()?.term ?: palavra.lowercase()

            // Preserva a capitalização original
            val palavraProcessada = when {
                palavra.all { it.isUpperCase() } -> sugestao.uppercase()
                palavra.firstOrNull()?.isUpperCase() == true -> {
                    sugestao.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
                }
                else -> sugestao
            }
            println("sugestao: $sugestao")
            println("palavraProcessada: $palavraProcessada")
            resultado.append(palavraProcessada)
        } else if (delimitador != null) {
            resultado.append(delimitador)
        }
    }

    val textoFinal = resultado.toString()
        .replace(Regex("""(?<=[\p{Ll}])-\s+(?=[\p{Ll}])"""), "")
        .replace(Regex("""([.,:;!?])\s*[.,:;!?]""")) {match ->
            match.groupValues[1]
        }
        .replace(Regex("""([.,:;!?])\1+"""), "$1")
        .trim()

    return textoFinal
}

//declarando função para vibrar ao interagir com algum gatilho
fun Context.vibrar(ms: Long = 50){
    val vibrador = if(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S){
        //adquire o administrador de vibração do android
        val adm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
        adm.defaultVibrator
    }else{
        //o mesmo, mas se o android for antigo
        @Suppress("DEPRECATION")
        getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S){
        //vibra se o android for atualizado
        vibrador.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
    }else{
        //vibra se o android for antigo
        @Suppress("DEPRECATION")
        vibrador.vibrate(ms)
    }
}

@SuppressLint("FlowOperatorInvokedInComposition")
@Composable
fun rememberTextToSpeech() : TextToSpeech{
    val context = LocalContext.current

    val ttsVelocidade by context.dataStore.data
        .map { it[TTS_VELOCIDADE_KEY] ?: DEFAULT_TTS_VELOCIDADE }
        .collectAsState(initial = DEFAULT_TTS_VELOCIDADE)

    var pronto by remember { mutableStateOf(false) }
    val tts = remember {
        var ttsRef: TextToSpeech? = null
        ttsRef = TextToSpeech(context){ status ->
            if (status == TextToSpeech.SUCCESS){
                ttsRef?.language = Locale("pt", "BR")
                ttsRef?.setSpeechRate(ttsVelocidade)
                pronto = true
            }
        }
        ttsRef!!
    }

    DisposableEffect(Unit){
        onDispose{
            tts.stop()
            tts.shutdown()
        }
    }
    LaunchedEffect(ttsVelocidade) {
        tts.setSpeechRate(ttsVelocidade)
    }
    return tts
}





