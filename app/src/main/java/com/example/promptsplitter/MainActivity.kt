package com.example.promptsplitter

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color(0xFF0F172A)
                ) {
                    PromptSplitterScreen()
                }
            }
        }
    }
}

@Composable
fun PromptSplitterScreen() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("prompt_splitter_prefs", Context.MODE_PRIVATE) }
    val coroutineScope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    var apiKey by remember { mutableStateOf(prefs.getString("gemini_api_key", "") ?: "") }
    var modelName by remember { mutableStateOf(prefs.getString("gemini_model", "gemini-2.5-flash") ?: "gemini-2.5-flash") }
    var instruction by remember { mutableStateOf("") }
    var prompts by remember { mutableStateOf<List<String>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var copiedIndex by remember { mutableStateOf<Int?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Image(
                painter = painterResource(id = R.mipmap.ic_launcher),
                contentDescription = "Prompt Splitter Logo",
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(14.dp))
            )
            Column {
                Text(
                    text = "Prompt Splitter",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = "Turn 1 instruction into 3 prompts",
                    fontSize = 13.sp,
                    color = Color(0xFF94A3B8)
                )
            }
        }

        OutlinedTextField(
            value = apiKey,
            onValueChange = {
                apiKey = it
                prefs.edit().putString("gemini_api_key", it.trim()).apply()
            },
            label = { Text("Gemini API Key") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = modelName,
            onValueChange = {
                modelName = it
                prefs.edit().putString("gemini_model", it.trim()).apply()
            },
            label = { Text("Gemini Model") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = instruction,
            onValueChange = { instruction = it },
            label = { Text("Initial Instruction") },
            placeholder = { Text("Describe your 3-part story or scene sequence...") },
            minLines = 3,
            maxLines = 6,
            modifier = Modifier.fillMaxWidth()
        )

        Button(
            onClick = {
                copiedIndex = null
                statusMessage = null
                val cleanKey = apiKey.trim()
                val cleanPrompt = instruction.trim()
                val cleanModel = modelName.trim().ifEmpty { "gemini-2.5-flash" }

                if (cleanKey.isEmpty()) {
                    statusMessage = "Please enter your Gemini API key first."
                    return@Button
                }
                if (cleanPrompt.isEmpty()) {
                    statusMessage = "Please enter an initial instruction."
                    return@Button
                }

                isLoading = true
                coroutineScope.launch {
                    try {
                        val generated = generateThreePrompts(cleanKey, cleanModel, cleanPrompt)
                        prompts = generated
                        if (generated.isEmpty()) {
                            statusMessage = "Could not parse 3 prompts from the response."
                        }
                    } catch (e: Exception) {
                        statusMessage = "Error: " + (e.message ?: "Request failed")
                    } finally {
                        isLoading = false
                    }
                }
            },
            enabled = !isLoading,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.dp,
                    color = Color.White
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text("Generating 3 Prompts...")
            } else {
                Text("Generate 3 Prompts", fontWeight = FontWeight.SemiBold)
            }
        }

        if (statusMessage != null) {
            Text(
                text = statusMessage ?: "",
                color = Color(0xFFF87171),
                fontSize = 13.sp
            )
        }

        prompts.forEachIndexed { index, promptText ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1E293B), RoundedCornerShape(14.dp))
                    .border(1.dp, Color(0xFF334155), RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Prompt " + (index + 1),
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF38BDF8),
                        fontSize = 15.sp
                    )
                    OutlinedButton(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clip = ClipData.newPlainText("Prompt " + (index + 1), promptText)
                            clipboard.setPrimaryClip(clip)
                            copiedIndex = index
                        }
                    ) {
                        Text(if (copiedIndex == index) "Copied" else "Copy")
                    }
                }
                Text(
                    text = promptText,
                    color = Color(0xFFF8FAFC),
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
            }
        }
    }
}

suspend fun generateThreePrompts(
    apiKey: String,
    modelName: String,
    userInstruction: String
): List<String> = withContext(Dispatchers.IO) {
    val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/" + modelName + ":generateContent?key=" + apiKey
    val url = URL(endpoint)
    val connection = (url.openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        doOutput = true
        connectTimeout = 20000
        readTimeout = 30000
    }

    val systemInstruction =
        "You are a prompt planner. Given the user's instruction, produce strictly 3 sequential prompts " +
        "(Part 1, Part 2, Part 3) that maintain visual and character consistency across parts. " +
        "Return ONLY valid JSON with this exact shape: " +
        "{\"prompts\": [\"prompt 1\", \"prompt 2\", \"prompt 3\"]}"

    val payload = JSONObject().apply {
        put("systemInstruction", JSONObject().apply {
            put("parts", org.json.JSONArray().put(JSONObject().put("text", systemInstruction)))
        })
        put("contents", org.json.JSONArray().put(
            JSONObject().apply {
                put("parts", org.json.JSONArray().put(JSONObject().put("text", userInstruction)))
            }
        ))
        put("generationConfig", JSONObject().apply {
            put("responseMimeType", "application/json")
        })
    }

    OutputStreamWriter(connection.outputStream, "UTF-8").use { writer ->
        writer.write(payload.toString())
        writer.flush()
    }

    val responseCode = connection.responseCode
    val stream = if (responseCode in 200..299) connection.inputStream else connection.errorStream
    val responseText = BufferedReader(InputStreamReader(stream, "UTF-8")).use { it.readText() }
    connection.disconnect()

    if (responseCode !in 200..299) {
        throw RuntimeException("HTTP " + responseCode + ": " + responseText)
    }

    val root = JSONObject(responseText)
    val candidates = root.optJSONArray("candidates") ?: return@withContext emptyList()
    if (candidates.length() == 0) return@withContext emptyList()

    val content = candidates.getJSONObject(0).optJSONObject("content") ?: return@withContext emptyList()
    val parts = content.optJSONArray("parts") ?: return@withContext emptyList()
    if (parts.length() == 0) return@withContext emptyList()

    val rawJson = parts.getJSONObject(0).optString("text", "")
    val parsed = JSONObject(rawJson)
    val promptsArray = parsed.optJSONArray("prompts") ?: return@withContext emptyList()

    val result = mutableListOf<String>()
    for (i in 0 until promptsArray.length()) {
        val item = promptsArray.optString(i, "").trim()
        if (item.isNotEmpty()) {
            result.add(item)
        }
    }
    result
}
