package com.dhanush.jarvis

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

data class ChatLine(val who: String, val message: String)

class MainActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        setContent { JarvisScreen(
            speak = { say(it) },
            handleOffline = { runOfflineCommand(it) },
            loadKey = { readApiKey() },
            saveKey = { saveApiKey(it) },
            onlineAsk = { prompt, key -> askOnline(prompt, key) }
        ) }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) tts?.language = Locale.US
    }

    private fun say(text: String) { tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis_reply") }

    private fun runOfflineCommand(raw: String): String {
        val q = raw.lowercase(Locale.getDefault())
        return when {
            q.contains("time") -> "The time is " + java.text.SimpleDateFormat("h:mm a", Locale.getDefault()).format(java.util.Date())
            q.contains("date") || q.contains("day") -> "Today is " + java.text.SimpleDateFormat("EEEE, d MMMM yyyy", Locale.getDefault()).format(java.util.Date())
            q.contains("open youtube") -> launchApp("com.google.android.youtube", "YouTube")
            q.contains("open whatsapp") -> launchApp("com.whatsapp", "WhatsApp")
            q.contains("open chrome") || q.contains("open browser") -> launchApp("com.android.chrome", "Chrome")
            q.contains("open settings") -> { startActivity(Intent(android.provider.Settings.ACTION_SETTINGS)); "Opening phone settings." }
            q.contains("call ") -> {
                val number = raw.substringAfter("call ", "").trim()
                if (number.isNotBlank()) {
                    startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")))
                    "Opening the dialer for $number. Please confirm the call."
                } else "Please say a phone number after call."
            }
            q.contains("search ") -> {
                val term = raw.substringAfter("search ").trim()
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(term))))
                "Searching the web for $term."
            }
            q.contains("hello") || q.contains("hi jarvis") -> "Hello. JARVIS is online locally and ready."
            else -> "I can handle that basic command offline. For intelligent answers, add an API key and use Online mode."
        }
    }

    private fun launchApp(packageName: String, label: String): String {
        val intent = packageManager.getLaunchIntentForPackage(packageName)
        return if (intent != null) { startActivity(intent); "Opening $label." } else "$label is not installed on this phone."
    }

    private fun prefs() = EncryptedSharedPreferences.create(
        "jarvis_secure_prefs",
        MasterKey.Builder(this).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        this,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )
    private fun readApiKey(): String = try { prefs().getString("api_key", "") ?: "" } catch (_: Exception) { "" }
    private fun saveApiKey(key: String) { prefs().edit().putString("api_key", key.trim()).apply() }

    private suspend fun askOnline(prompt: String, key: String): String = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL("https://api.openai.com/v1/responses").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 20000
                readTimeout = 30000
                doOutput = true
                setRequestProperty("Authorization", "Bearer $key")
                setRequestProperty("Content-Type", "application/json")
            }
            val body = JSONObject()
                .put("model", "gpt-4.1-mini")
                .put("input", "You are JARVIS, a concise, helpful Android voice assistant. User: $prompt")
                .toString()
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val stream = if (connection.responseCode in 200..299) connection.inputStream else connection.errorStream
            val response = stream.bufferedReader().use { it.readText() }
            if (connection.responseCode !in 200..299) {
                val error = JSONObject(response).optJSONObject("error")?.optString("message")
                "Online request failed: ${error ?: "HTTP ${connection.responseCode}"}"
            } else {
                val root = JSONObject(response)
                val output = root.optJSONArray("output")
                val texts = mutableListOf<String>()
                if (output != null) for (i in 0 until output.length()) {
                    val content = output.optJSONObject(i)?.optJSONArray("content") ?: continue
                    for (j in 0 until content.length()) {
                        val item = content.optJSONObject(j) ?: continue
                        if (item.optString("type") == "output_text") texts.add(item.optString("text"))
                    }
                }
                texts.joinToString("\n").ifBlank { "I received an empty response." }
            }
        } catch (e: Exception) {
            "I couldn't reach the AI service. Check your internet connection and API key."
        } finally { connection?.disconnect() }
    }

    override fun onDestroy() {
        tts?.stop(); tts?.shutdown()
        super.onDestroy()
    }
}

@Composable
fun JarvisScreen(
    speak: (String) -> Unit,
    handleOffline: (String) -> String,
    loadKey: () -> String,
    saveKey: (String) -> Unit,
    onlineAsk: suspend (String, String) -> String
) {
    val bg = Color(0xFF050B18)
    val cyan = Color(0xFF55DFFF)
    var input by remember { mutableStateOf("") }
    var apiKey by remember { mutableStateOf(loadKey()) }
    var online by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var showKey by remember { mutableStateOf(false) }
    val lines = remember { mutableStateListOf(ChatLine("JARVIS", "Good evening. Systems initialized. How may I assist you?")) }
    val scope = rememberCoroutineScope()

    val speechLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!spoken.isNullOrBlank()) input = spoken
    }

    fun submit() {
        val prompt = input.trim()
        if (prompt.isEmpty() || busy) return
        lines.add(ChatLine("YOU", prompt))
        input = ""
        if (online && apiKey.isNotBlank()) {
            busy = true
            scope.launch {
                val answer = onlineAsk(prompt, apiKey)
                lines.add(ChatLine("JARVIS", answer))
                speak(answer)
                busy = false
            }
        } else {
            val answer = handleOffline(prompt)
            lines.add(ChatLine("JARVIS", answer))
            speak(answer)
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = cyan, background = bg, surface = Color(0xFF0C1830),
        onBackground = Color(0xFFE6F7FF), onSurface = Color(0xFFE6F7FF)
    )) {
        Column(
            Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF102746), bg, Color(0xFF02050C))).padding(16.dp)
        ) {
            Text("J.A.R.V.I.S", color = cyan, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Text("PERSONAL AI ASSISTANT  •  V1.0", color = Color(0xFF8CB7D2), fontSize = 10.sp)
            Spacer(Modifier.height(18.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(Modifier.size(116.dp).background(Color(0x2238DFFF), CircleShape), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(82.dp).background(Color(0x3349DFFF), CircleShape), contentAlignment = Alignment.Center) {
                        Text("J", color = cyan, fontSize = 52.sp, fontWeight = FontWeight.Light)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("MODE", color = Color(0xFF8CB7D2), fontSize = 12.sp)
                Spacer(Modifier.width(12.dp))
                FilterChip(selected = !online, onClick = { online = false }, label = { Text("OFFLINE") })
                Spacer(Modifier.width(8.dp))
                FilterChip(selected = online, onClick = { online = true }, label = { Text("ONLINE AI") })
            }
            if (online) {
                OutlinedTextField(
                    value = apiKey, onValueChange = { apiKey = it; saveKey(it) },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("OpenAI API key") },
                    visualTransformation = PasswordVisualTransformation()
                )
                Text("API usage may incur separate charges. Never share your key.", color = Color(0xFFFFC66D), fontSize = 10.sp)
            }
            Spacer(Modifier.height(8.dp))
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(lines) { line ->
                    val user = line.who == "YOU"
                    Surface(
                        color = if (user) Color(0xFF123B55) else Color(0xFF0C1C32),
                        shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text(line.who, color = if (user) cyan else Color(0xFF7EF0B2), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(4.dp))
                            Text(line.message, color = Color(0xFFE6F7FF), fontSize = 14.sp)
                        }
                    }
                }
                if (busy) item { CircularProgressIndicator(color = cyan, modifier = Modifier.size(24.dp)) }
            }
            OutlinedTextField(
                value = input, onValueChange = { input = it },
                modifier = Modifier.fillMaxWidth(), label = { Text("Talk to JARVIS...") },
                keyboardOptions = KeyboardOptions.Default
            )
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                        putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to JARVIS")
                    }
                    try { speechLauncher.launch(intent) } catch (_: Exception) {
                        lines.add(ChatLine("JARVIS", "Speech recognition is not available on this device."))
                    }
                }, modifier = Modifier.weight(1f)) { Text("🎙 VOICE") }
                Button(onClick = { submit() }, enabled = !busy && input.isNotBlank(), modifier = Modifier.weight(1f)) { Text("SEND") }
            }
            Text("Offline commands: time, date, open YouTube, open WhatsApp, open settings, call 123, search cats", color = Color(0xFF7198B5), fontSize = 10.sp)
        }
    }
}
