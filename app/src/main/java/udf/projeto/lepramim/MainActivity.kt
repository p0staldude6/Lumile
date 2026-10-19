package udf.projeto.lepramim

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.util.Size
import android.view.ScaleGestureDetector
import android.view.Surface
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.AspectRatio
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceOrientedMeteringPointFactory
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Camera
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.ExpandCircleDown
import androidx.compose.material.icons.filled.West
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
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
import kotlinx.coroutines.guava.await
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

//Criando controle de navegacao
@Composable
fun NavControle(prevTextoLido: MutableList<String>){
    val navControlador = rememberNavController()
    val context = LocalContext.current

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
        0.5,
        0.5,
        0.5,
        0.5,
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
    }

    LaunchedEffect(Unit) {
        try{
            CoroutineScope(Dispatchers.Main).launch {
                var tentativa = 0
                while (tentativa < 20){
                    val status = tts.speak("Lumilê inicializado. Aponte a câmera e toque no botão no canto inferior da tela para capturar o texto.", TextToSpeech.QUEUE_FLUSH, null, "greetings")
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

fun TratarTextoParaArmazenamento(string: String, symSpellCheck: SymSpellCheck): String{
    val l = string.split("\\s+".toRegex())

    var semiFinal = mutableListOf<String>()

    for (i in l) {
        semiFinal.add(symSpellCheck
            .lookup(i)
            .firstOrNull()
            ?.term
            ?:i)
        println("Palavra $i encontrada: ${semiFinal.last()}")
    }
    var textoFinal = semiFinal.joinToString(" ")
        .replace(Regex("""(?<=[\p{Ll}])-\s+(?=[\p{Ll}])"""), "")
        .replace(Regex("""\s{2,}"""), " ")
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

@Composable
fun LidosRecentes(navController: NavController, prevTextoLido: MutableList<String>, textToSpeech: TextToSpeech){
    val context = LocalContext.current
    Box(
        modifier = Modifier
            .background(Color.Black)
            .fillMaxSize()
    ){
        Button(
            onClick = {
                context.vibrar(25)
                navController.navigate("home")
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
                .verticalScroll(rememberScrollState()),
             //   .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            for (i in prevTextoLido) {
                Button(
                    onClick = {
                        textToSpeech.speak(i.replace("\n", " "), TextToSpeech.QUEUE_FLUSH, null, "ocr-id")
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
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
                        color = Color.White,
                        modifier = Modifier,
                        //softWrap = true,
                        fontSize = 23.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(16.dp)
                        .background(color = Color.White)
                )
            }
        }
    }
    LaunchedEffect(Unit) {
        try{
            CoroutineScope(Dispatchers.Main).launch {
                var tentativa = 0
                while (tentativa < 20){
                    val status = textToSpeech.speak("Histórico aberto. Aperte no texto desejado para ouvir novamente.", TextToSpeech.QUEUE_FLUSH, null, "greetings")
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


@Composable
fun rememberTextToSpeech() : TextToSpeech{
    val context = LocalContext.current
    var pronto by remember { mutableStateOf(false) }
    val tts = remember {
        var ttsRef: TextToSpeech? = null
        ttsRef = TextToSpeech(context){ status ->
            if (status == TextToSpeech.SUCCESS){
                ttsRef?.language = Locale("pt", "BR")
                ttsRef?.setSpeechRate(0.7f)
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
    return tts
}

@SuppressLint("RestrictedApi", "ClickableViewAccessibility")
@OptIn(ExperimentalGetImage::class)
@Composable
fun CameraTela(navController: NavController, prevTextoLido : MutableList<String>, textToSpeech: TextToSpeech, symSpellCheck: SymSpellCheck)
{
    println("Entrando na função compose de CameraTela")
    val context = LocalContext.current

    //--acessando configuracao local com a finalidade de saber a oreintação da tela
    val config = LocalConfiguration.current
    val horizontal = config.orientation == Configuration.ORIENTATION_LANDSCAPE

    var ultimoTexto by remember {mutableStateOf("Aponte a camera para o texto")}

    val  lifecycleOwner = LocalLifecycleOwner.current

    var lensFacing  by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }

    //val recentes = LidosRecentes()

    val previewView = remember{
        PreviewView(context)
    }

    var frameCount = 0

    var processando by remember {
        mutableStateOf(false)
    }

    //--declarando variavel para verificacao de toque
    var toque by remember { mutableStateOf(false) }

    //--definindo timer (usar o ms do sistema(S) para subtrair do ultimo tempo(U) em que o rsultado foi igual a 5000)
    //ex.: S - U > 5000
    var ultimoTempo by remember { mutableStateOf(0L)}

    //--configurando o reconhecedor de caracteres
    val reconhecedor = remember { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    //--resolucao da camera
    val res = if (!horizontal) Size(720,1290) else Size(1290,720)
    val seletorResolucao = ResolutionSelector.Builder()
        .setAspectRatioStrategy(
            AspectRatioStrategy(
                AspectRatio.RATIO_16_9,
                AspectRatioStrategy.FALLBACK_RULE_AUTO
            )
        )
        .setResolutionStrategy(
            ResolutionStrategy(
                res,
                ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
            )
        ).build()

    //--adquirindo provedor de camera
    //val cameraProvider = ProcessCameraProvider.getInstance(context).await()
    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }

    //--variaveis pertinentes ao foco da camera
    val factory = SurfaceOrientedMeteringPointFactory(1f,1f)
    val point = factory.createPoint(0.5f,0.5f)

    //--declarando acao de foco da camera
    val acao = FocusMeteringAction.Builder(point)
        .setAutoCancelDuration(3, java.util.concurrent.TimeUnit.SECONDS)
        .build()

    LaunchedEffect(lensFacing) {
        println("valor de lensFacing $lensFacing")
        when (lensFacing){
            1 -> {
                textToSpeech.speak(
                    "Camera traseira inicializada! Aponte ao texto desejado.",
                    TextToSpeech.QUEUE_FLUSH,
                    null,
                    "start"
                )
                println("Camera traseira inicializada\nValor de lensFacing: $lensFacing")
            }
            else -> {
                textToSpeech.speak(
                    "Camera frontal inicializada! Aponte ao texto desejado.",
                    TextToSpeech.QUEUE_FLUSH,
                    null,
                    "start"
                )
                println("Camera frontal inicializada\nValor de lensFacing: $lensFacing")
            }
        }
        /*if (lensFacing == 1){
            println("Executando sinal sonoro de sucesso de incializacao")
            tts.speak("Camera traseira inicializada com sucesso! Aponte ao texto desejado.", TextToSpeech.QUEUE_FLUSH, null, "start")
        }else{
            println("Executando sinal sonoro de sucesso de incializacao")
            tts.speak("Camera frontal inicializada com sucesso! Aponte ao texto desejado.", TextToSpeech.QUEUE_FLUSH, null, "start")
        }*/

        //--configurando preview
        val preview = Preview.Builder()
            .setResolutionSelector(seletorResolucao)
            .build().also {
            it.setSurfaceProvider(previewView.surfaceProvider)
        }

        //--configurando provedor da camera
        val provider = ProcessCameraProvider.getInstance(context).await()
        cameraProvider = provider

        //--iniciando com a camera traseira, sempre -- inutilizado
        //val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
        val cameraSelector = CameraSelector.Builder()
            .requireLensFacing(lensFacing)
            .build()

        //--colhendo rotacao
        val display = (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager)
            .defaultDisplay
        //cadeia de if elses necessária, senão crasha
        val rotacao = if (display.rotation == 90) Surface.ROTATION_90 else if(display.rotation == 180) Surface.ROTATION_180 else Surface.ROTATION_0

        //--configurando analisador das capturas
        val analisador = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
            .setResolutionSelector(seletorResolucao)
            .setTargetRotation(rotacao)
            .build()

        try{
            //--criando o analisador
            analisador.setAnalyzer(ContextCompat.getMainExecutor(context)){
                imageProxy ->
                    //--incrementando contador de frames
                    frameCount++

                    var agoraMs = System.currentTimeMillis()

                    if(agoraMs - ultimoTempo > 5000 && frameCount % 30 == 0 && !processando && toque){
                        processando = true

                        toque = false

                        val imagem = imageProxy.image
                        if (imagem != null){
                            val produtoImagem = InputImage.fromMediaImage(
                                imagem,
                                rotacao
                            )

                            reconhecedor.process(produtoImagem)
                                .addOnSuccessListener{
                                    visionText->
                                    val texto = visionText.textBlocks
                                        .joinToString{it.text}
                                        .trim()
                                    println("esse é o valor de texto: $texto")
                                    //--so recolhe e processa a imagem se tiver passado mais de 5 segundos desde a ultima vez
                                    if (texto.isNotBlank() && texto != prevTextoLido.last()){
                                        textToSpeech.speak("Texto encontrado!", TextToSpeech.QUEUE_FLUSH, null, "ocr-id")
                                        context.vibrar(500)
                                        val textoFinal = TratarTextoParaArmazenamento(texto, symSpellCheck)

                                        textToSpeech.speak(textoFinal.replace("\n", " "), TextToSpeech.QUEUE_ADD, null, "ocr-id")
                                        prevTextoLido.add(textoFinal)

                                        //println(texto)
                                        println("esse é o valor de prevTextoLido: $prevTextoLido")
                                        //--OBRIGATORIAMENTE atualiza ultimoTempo para o valor de agoraMs
                                        ultimoTempo = agoraMs
                                        ultimoTexto = prevTextoLido.last()
                                    }else{
                                        //context.vibrar(100)
                                    }
                                }
                                .addOnCompleteListener {
                                    processando = false
                                    imageProxy.close()
                                }
                        }else{
                            processando = false
                            context.vibrar(30)
                            imageProxy.close()
                        }
                }else{
                    //context.vibrar(20)
                    imageProxy.close()
                }
            }
        }catch (e: Exception) {
            //cameraEstado = CameraEstado.Erro(e.toString())
            println("Erro: ${e}")
        }
        //--associando lifeCycle no caso de detectar a camera
        provider.unbindAll()
        val camera = provider.bindToLifecycle(
            lifecycleOwner,
            cameraSelector,
            preview,
            analisador
        )

        camera.cameraControl.startFocusAndMetering(
            acao
        )
        //-- configurando o zoom da camera com pinça (provisorio, talvez)
        val listener = object :  ScaleGestureDetector.SimpleOnScaleGestureListener(){
            override fun onScale(detector: ScaleGestureDetector): Boolean{
                val currentZoom = camera.cameraInfo.zoomState.value?.zoomRatio ?: 1f
                val newZoom = currentZoom * detector.scaleFactor

                camera.cameraControl.setZoomRatio(newZoom.coerceIn(1f,5f))
                return true
            }
        }

        val scaleDetector = ScaleGestureDetector(context, listener)

        previewView.setOnTouchListener { _ , event ->
            scaleDetector.onTouchEvent(event)
            true
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ){
        AndroidView(
            factory = {previewView },
            modifier = Modifier
                .fillMaxWidth(if (!horizontal) 1f else 0.785f)
                .fillMaxHeight(if (!horizontal)0.785f else 1f)
                .background(Color.Blue)
        )
        Button(
            onClick = {
                toque = true
                textToSpeech.speak("Capturando", TextToSpeech.QUEUE_FLUSH, null, "aviso")
            },
            modifier = Modifier
                .fillMaxWidth(if (!horizontal) 1f else 0.1f)
                .fillMaxHeight(if (horizontal) 1f else 0.1f)
                .align(if(!horizontal) Alignment.BottomCenter else Alignment.CenterEnd),
            shape = RectangleShape,
            colors = ButtonColors(
                Color.Black,
                        Color.White,
                Color.Black,
                Color.White
            )
        ) {
            Icon(
                imageVector = Icons.Default.Camera,
                "Capturar imagem",
                modifier = Modifier
                    .size(90.dp),
            )
        }
        Button(
            onClick = {
                context.vibrar(100)
                lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK){
                    CameraSelector.LENS_FACING_FRONT
                }else{
                    CameraSelector.LENS_FACING_BACK
                }
            },
            modifier = Modifier
                .height(80.dp)
                .width(80.dp)
                .align(Alignment.CenterEnd)
                .offset(x = 0.dp, y = 250.dp),
            true,
            shape = CircleShape,
            ButtonColors(
                Color.Black,
                Color.White,
                disabledContainerColor = Color.Black,
                disabledContentColor = Color.White
            ),
            border = BorderStroke(3.dp, Color.White)
        ) {
            Icon(
                imageVector = Icons.Default.Cameraswitch,
                "Trocar de camera",
                modifier = Modifier.size(32.dp)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Transparent)
                .align(Alignment.TopCenter)
                .height(120.dp)
        ){
            Button(
                onClick = {
                    context.vibrar(50)
                    navController.navigate("recentes")
                },
                modifier = Modifier
                    .fillMaxSize()
                    .align(Alignment.BottomEnd)
                    .width(100.dp),
                true,
                shape = RectangleShape,
                ButtonColors(
                    Color.Transparent,
                    Color.White,
                    Color.Transparent,
                    Color.White
                )
               // border = BorderStroke(3.dp, Color.White)

            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Transparent)
                        .height(130.dp),
                    contentAlignment = Alignment.Center
                ){
                    Text(
                        //--ultimoTexto eh atualizado a cada leitura da camera pelo analisador
                        ultimoTexto,
                        color = Color.White,
                        modifier = Modifier,
                        maxLines = 2,
                        fontSize = 23.sp,
                        fontWeight = FontWeight.ExtraBold
                        /*style = TextStyle(
                            shadow = Shadow(
                                color = Color.Black,
                                offset = Offset(2f,2f),
                                blurRadius = 4f
                            ),
                            drawStyle = Stroke(
                                miter = 10f,
                                width = 8f,
                                join = StrokeJoin.Round
                            )
                        )*/
                    )
                    Icon(
                        imageVector = Icons.Default.ExpandCircleDown,
                        "Acessar histórico",
                        modifier = Modifier
                            .height(50.dp)
                            .width(50.dp)
                            .offset(x = 0.dp, y = 35.dp)
                    )
                }
            }
        }
    }
}




