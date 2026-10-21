package udf.projeto.lepramim

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.speech.tts.TextToSpeech
import android.util.Size
import android.view.ScaleGestureDetector
import android.view.Surface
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.LaunchedEffect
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
import kotlinx.coroutines.guava.await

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