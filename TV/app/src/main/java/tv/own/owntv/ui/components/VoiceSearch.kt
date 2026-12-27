package tv.own.owntv.ui.components

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

/** TV build: voice input for a search field. [listening] drives the microphone's look; [toggle] starts or stops. */
class VoiceSearch internal constructor(private val listeningState: State<Boolean>, val toggle: () -> Unit) {
    val listening: Boolean get() = listeningState.value
}

/**
 * Recognises speech in the app through Google TV's own recognition service (the remote's microphone),
 * handing each partial and the final text to [onText] as it is heard. The TV's voice *activity* is an
 * Assistant screen that never returns the text, so it is not used. Asks for RECORD_AUDIO the first time.
 */
@Composable
fun rememberVoiceSearch(onText: (String) -> Unit): VoiceSearch {
    val context = LocalContext.current
    val currentOnText by rememberUpdatedState(onText)
    val listeningState = remember { mutableStateOf(false) }
    var listening by listeningState
    val recognizer = remember {
        val tv = ComponentName(GOOGLE_TV_VOICE, GOOGLE_TV_RECOGNIZER)
        val hasTv = runCatching { context.packageManager.getServiceInfo(tv, 0) }.isSuccess
        when {
            !SpeechRecognizer.isRecognitionAvailable(context) -> null
            hasTv -> SpeechRecognizer.createSpeechRecognizer(context, tv)
            else -> SpeechRecognizer.createSpeechRecognizer(context)
        }
    }
    DisposableEffect(recognizer) {
        recognizer?.setRecognitionListener(object : RecognitionListener {
            fun text(b: Bundle?) = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.takeIf { it.isNotBlank() }
            override fun onPartialResults(b: Bundle?) { text(b)?.let(currentOnText) }
            override fun onResults(b: Bundle?) { text(b)?.let(currentOnText); listening = false }
            override fun onError(error: Int) { listening = false }
            override fun onEndOfSpeech() = Unit
            override fun onReadyForSpeech(p: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rms: Float) = Unit
            override fun onBufferReceived(buf: ByteArray?) = Unit
            override fun onEvent(type: Int, p: Bundle?) = Unit
        })
        onDispose { recognizer?.destroy() }
    }
    fun listen() {
        val r = recognizer ?: return
        if (listening) { r.stopListening(); listening = false; return }
        listening = true
        r.startListening(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true),
        )
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) listen() }
    return remember {
        VoiceSearch(listeningState) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) listen()
            else permission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
}

/** Google TV's voice input (the remote's microphone) and its recognition service. */
private const val GOOGLE_TV_VOICE = "com.google.android.katniss"
private const val GOOGLE_TV_RECOGNIZER = "com.google.android.apps.tvsearch.voice.recognition.KatnissRecognitionService"
