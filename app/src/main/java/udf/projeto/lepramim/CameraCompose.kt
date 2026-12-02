package udf.projeto.lepramim

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.speech.tts.TextToSpeech
import android.util.Size
import android.view.OrientationEventListener
import android.view.ScaleGestureDetector
import android.view.WindowManager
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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Camera
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.ExpandCircleDown
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.core.content.ContextCompat
import androidx.navigation.NavController
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import io.github.mightguy.spellcheck.symspell.impl.SymSpellCheck
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.guava.await

@SuppressLint("RestrictedApi", "ClickableViewAccessibility")
@OptIn(ExperimentalGetImage::class)
@Composable
fun CameraTela(navController: NavController, prevTextoLido : MutableList<String>, textToSpeech: TextToSpeech, symSpellCheck: SymSpellCheck)
{
    println("Entrando na função compose de CameraTela")
    val context = LocalContext.current

    val ttsVolume by remember(context) {
        context.dataStore.data
            .map { it[TTS_VOLUME_KEY] ?: DEFAULT_TTS_VOLUME }
    }.collectAsState(initial = DEFAULT_TTS_VOLUME)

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
    var modoManual by remember { mutableStateOf(false) }

    val entrarModoManual: () -> Unit = {
        if (!modoManual) {
            context.vibrar(50)
            modoManual = true
            textToSpeech.falar("Modo manual ativado.", volume = ttsVolume, utteranceId = "manual")
        }
    }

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

    val windowManager = remember(context) { context.getSystemService(Context.WINDOW_SERVICE) as WindowManager }
    var displayRotation by remember { mutableIntStateOf(windowManager.defaultDisplay.rotation) }

    DisposableEffect(context) {
        val listener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(orientation: Int) {
                val current = windowManager.defaultDisplay.rotation
                if (current != displayRotation) {
                    displayRotation = current
                }
            }
        }
        if (listener.canDetectOrientation()) {
            listener.enable()
        }
        onDispose {
            listener.disable()
        }
    }

    LaunchedEffect(lensFacing, displayRotation) {
        println("valor de lensFacing $lensFacing, displayRotation $displayRotation")
        when (lensFacing){
            1 -> {
                textToSpeech.falar(
                    "Camera traseira inicializada! Aponte ao texto desejado.",
                    volume = ttsVolume,
                    utteranceId = "start"
                )
                println("Camera traseira inicializada\nValor de lensFacing: $lensFacing")
            }
            else -> {
                textToSpeech.falar(
                    "Camera frontal inicializada! Aponte ao texto desejado.",
                    volume = ttsVolume,
                    utteranceId = "start"
                )
                println("Camera frontal inicializada\nValor de lensFacing: $lensFacing")
            }
        }

        //--configurando preview
        val preview = Preview.Builder()
            .setResolutionSelector(seletorResolucao)
            .setTargetRotation(displayRotation)
            .build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }

        //--configurando provedor da camera
        val provider = ProcessCameraProvider.getInstance(context).await()
        cameraProvider = provider

        val cameraSelector = CameraSelector.Builder()
            .requireLensFacing(lensFacing)
            .build()

        //--configurando analisador das capturas
        val analisador = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
            .setResolutionSelector(seletorResolucao)
            .setTargetRotation(displayRotation)
            .build()

        try{
            //--criando o analisador
            analisador.setAnalyzer(ContextCompat.getMainExecutor(context)){
                    imageProxy ->
                //--incrementando contador de frames
                frameCount++

                var agoraMs = System.currentTimeMillis()

                val deveExecutarLeituraAutomatica =
                    !modoManual && !processando && !textToSpeech.isSpeaking && agoraMs - ultimoTempo >= 1000L
                if (deveExecutarLeituraAutomatica || (!processando && toque)) {
                    processando = true
                    toque = false

                    val imagem = imageProxy.image
                    if (imagem != null){
                        val produtoImagem = InputImage.fromMediaImage(
                            imagem,
                            imageProxy.imageInfo.rotationDegrees
                        )

                        reconhecedor.process(produtoImagem)
                            .addOnSuccessListener{
                                    visionText->
                                val texto = if (visionText.textBlocks.isNotEmpty()) {
                                    visionText.textBlocks
                                        .sortedBy { block -> block.boundingBox?.top ?: 0 }
                                        .joinToString("\n") { bloco ->
                                            bloco.lines
                                                .sortedBy { line -> line.boundingBox?.top ?: 0 }
                                                .joinToString(" ") { line -> line.text }
                                        }.trim()
                                } else {
                                    visionText.text.trim()
                                }
                                println("esse é o valor de texto: $texto")
                                //--so recolhe e processa a imagem se tiver passado mais de 5 segundos desde a ultima vez
                                if (texto.isNotBlank() && texto != prevTextoLido.lastOrNull()){
                                    textToSpeech.falar("Texto encontrado!", volume = ttsVolume, utteranceId = "ocr-id")
                                    val textoFinal = TratarTextoParaArmazenamento(texto, symSpellCheck)

                                    textToSpeech.falar(textoFinal.replace("\n", " "), queueMode = TextToSpeech.QUEUE_ADD, volume = ttsVolume, utteranceId = "ocr-id")
                                    prevTextoLido.add(textoFinal)

                                    //println(texto)
                                    println("esse é o valor de prevTextoLido: $prevTextoLido")
                                    //--OBRIGATORIAMENTE atualiza ultimoTempo para o valor de agoraMs
                                    ultimoTempo = agoraMs
                                    ultimoTexto = prevTextoLido.lastOrNull() ?: "Aponte a camera para o texto"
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

        previewView.setOnTouchListener { _, event ->
            if (event.actionMasked == android.view.MotionEvent.ACTION_DOWN) {
                entrarModoManual()
            }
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
            factory = { previewView },
            modifier = Modifier
                .align(if (!horizontal) Alignment.Center else Alignment.CenterStart)
                .fillMaxWidth(if (!horizontal) 1f else 0.82f)
                .fillMaxHeight()
                .background(Color.Black)
        )
        Button(
            onClick = {
                entrarModoManual()
                toque = true
                textToSpeech.falar("Capturando", volume = ttsVolume, utteranceId = "aviso")
            },
            modifier = Modifier
                .fillMaxWidth(if (!horizontal) 1f else 0.18f)
                .fillMaxHeight(if (!horizontal) 0.12f else 1f)
                .align(if (!horizontal) Alignment.BottomCenter else Alignment.CenterEnd),
            shape = RectangleShape,
            colors = ButtonColors(
                containerColor = Color(0xFFFFFF00), // Amarelo vibrante para alto contraste
                contentColor = Color.Black,
                disabledContainerColor = Color.DarkGray,
                disabledContentColor = Color.White
            ),
            border = BorderStroke(4.dp, Color.Black)
        ) {
            Icon(
                imageVector = Icons.Default.Camera,
                contentDescription = "Capturar imagem",
                modifier = Modifier.size(if (!horizontal) 60.dp else 48.dp)
            )
        }
        Button(
            onClick = {
                entrarModoManual()
                lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK){
                    CameraSelector.LENS_FACING_FRONT
                }else{
                    CameraSelector.LENS_FACING_BACK
                }
            },
            modifier = if (!horizontal) {
                Modifier
                    .size(70.dp)
                    .align(Alignment.BottomEnd)
                    .offset(x = (-16).dp, y = (-90).dp)
            } else {
                Modifier
                    .size(60.dp)
                    .align(Alignment.TopEnd)
                    .offset(x = (-8).dp, y = 8.dp)
            },
            enabled = true,
            shape = CircleShape,
            colors = ButtonColors(
                containerColor = Color.White,
                contentColor = Color.Black,
                disabledContainerColor = Color.Gray,
                disabledContentColor = Color.White
            ),
            border = BorderStroke(4.dp, Color.Black)
        ) {
            Icon(
                imageVector = Icons.Default.Cameraswitch,
                contentDescription = "Trocar de camera",
                modifier = Modifier.size(36.dp)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth(if (!horizontal) 1f else 0.82f)
                .background(Color.Black.copy(alpha = 0.75f))
                .align(if (!horizontal) Alignment.TopCenter else Alignment.TopStart)
                .height(if (!horizontal) 110.dp else 75.dp)
        ){
            Button(
                onClick = {
                    navController.navigate("recentes")
                },
                modifier = Modifier.fillMaxSize(),
                enabled = true,
                shape = RectangleShape,
                colors = ButtonColors(
                    Color.Transparent,
                    Color.White,
                    Color.Transparent,
                    Color.White
                )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ){
                    Text(
                        text = ultimoTexto,
                        color = Color(0xFFFFFF00), // Texto em amarelo para contraste sobre o preto
                        modifier = Modifier,
                        maxLines = if (!horizontal) 2 else 1,
                        fontSize = if (!horizontal) 22.sp else 18.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Icon(
                        imageVector = Icons.Default.ExpandCircleDown,
                        contentDescription = "Acessar histórico",
                        modifier = Modifier
                            .size(36.dp)
                            .align(Alignment.BottomCenter)
                            .offset(y = if (!horizontal) 12.dp else 6.dp),
                        tint = Color.White
                    )
                }
            }
        }
    }
}