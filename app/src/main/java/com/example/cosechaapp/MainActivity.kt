package com.example.cosechaapp

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { CosechaApp() }
    }
}

enum class Screen {
    MENU,
    COSECHA,
    REMISION,
    ENVIADO
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CosechaApp() {
    val context = LocalContext.current
    val queueManager = remember { QueueManager(context) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var currentScreen by rememberSaveable { mutableStateOf(Screen.MENU) }
    val isWide = LocalConfiguration.current.screenWidthDp >= 900

    DisposableEffect(Unit) {
        val stop = queueManager.observeNetwork {
            queueManager.flushQueueIfOnline()
        }
        onDispose { stop() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Cosecha App - Android") },
                actions = {
                    if (!isWide) {
                        TextButton(onClick = { currentScreen = Screen.MENU }) { Text("Menú") }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbar) }
    ) { padding ->
        Row(modifier = Modifier.fillMaxSize().padding(padding)) {
            Box(modifier = Modifier.weight(1f)) {
                when (currentScreen) {
                    Screen.MENU -> MenuScreen(
                        onCosecha = { currentScreen = Screen.COSECHA },
                        onRemision = { currentScreen = Screen.REMISION }
                    )

                    Screen.COSECHA -> CosechaScreen(
                        onNavigate = { currentScreen = it },
                        queueManager = queueManager,
                        onOfflineSaved = {
                            scope.launch {
                                snackbar.showSnackbar("Guardado en cola, se enviará cuando haya conexión")
                            }
                        },
                        onInvalidForm = {
                            scope.launch {
                                snackbar.showSnackbar("Completa todos los campos obligatorios")
                            }
                        }
                    )

                    Screen.REMISION -> PlaceholderScreen("Remisión - Calidad & Transporte")
                    Screen.ENVIADO -> EnviadoScreen(onBackMenu = { currentScreen = Screen.MENU })
                }
            }

            if (isWide) {
                SideMenu(
                    modifier = Modifier.width(280.dp),
                    onCosecha = { currentScreen = Screen.COSECHA },
                    onRemision = { currentScreen = Screen.REMISION }
                )
            }
        }
    }
}

@Composable
fun MenuScreen(onCosecha: () -> Unit, onRemision: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Pantalla principal", fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Button(onClick = onCosecha, modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
            Text("Cosecha Diaria")
        }
        Button(onClick = onRemision, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Text("Remisión - Calidad & Transporte")
        }
    }
}

@Composable
fun SideMenu(modifier: Modifier = Modifier, onCosecha: () -> Unit, onRemision: () -> Unit) {
    Card(modifier = modifier.fillMaxSize().padding(12.dp)) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text("Navegación", fontWeight = FontWeight.Bold)
            Button(onClick = onCosecha, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                Text("Cosecha Diaria")
            }
            Button(onClick = onRemision, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Text("Remisión - Calidad & Transporte")
            }
        }
    }
}

@Composable
fun CosechaScreen(
    onNavigate: (Screen) -> Unit,
    queueManager: QueueManager,
    onOfflineSaved: () -> Unit,
    onInvalidForm: () -> Unit
) {
    val dimensiones = remember {
        mapOf(
            "L001" to mapOf("Finca" to "El Progreso", "Bloque" to "B-12", "Variedad" to "Tomate"),
            "L002" to mapOf("Finca" to "Santa Ana", "Bloque" to "A-03", "Variedad" to "Pimentón")
        )
    }

    var lote by rememberSaveable { mutableStateOf("") }
    var fecha by rememberSaveable { mutableStateOf("") }
    var operario by rememberSaveable { mutableStateOf("") }
    var kilos by rememberSaveable { mutableStateOf("") }

    val dimensionesEncontradas = dimensiones[lote.trim().uppercase()] ?: emptyMap()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text("Cosecha Diaria", fontSize = 24.sp, fontWeight = FontWeight.Bold)

        Card(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
            Column(Modifier.padding(12.dp)) {
                Text("Hechos (manual)", fontWeight = FontWeight.Bold)
                OutlinedTextField(value = lote, onValueChange = { lote = it }, label = { Text("Lote") }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                OutlinedTextField(value = fecha, onValueChange = { fecha = it }, label = { Text("Fecha") }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                OutlinedTextField(value = operario, onValueChange = { operario = it }, label = { Text("Operario") }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                OutlinedTextField(value = kilos, onValueChange = { kilos = it }, label = { Text("Kilos") }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            }
        }

        Card(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
            Column(Modifier.padding(12.dp)) {
                Text("Dimensiones (autorrelleno por lote)", fontWeight = FontWeight.Bold)
                if (dimensionesEncontradas.isEmpty()) {
                    Text("Sin datos aún. Aquí aparecerán los datos de la base de datos.", modifier = Modifier.padding(top = 8.dp))
                } else {
                    dimensionesEncontradas.forEach { (k, v) ->
                        Text("$k: $v", modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
        }

        Button(
            onClick = {
                if (lote.isBlank() || fecha.isBlank() || operario.isBlank() || kilos.isBlank()) {
                    onInvalidForm()
                    return@Button
                }
                val record = Record(lote, fecha, operario, kilos, dimensionesEncontradas)
                if (queueManager.isOnline()) {
                    queueManager.sendNow(record)
                    onNavigate(Screen.ENVIADO)
                } else {
                    queueManager.enqueue(record)
                    onOfflineSaved()
                    lote = ""
                    fecha = ""
                    operario = ""
                    kilos = ""
                }
            },
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp)
        ) {
            Text("Enviar")
        }
    }
}

@Composable
fun PlaceholderScreen(title: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("$title\n\nPendiente por implementar", textAlign = TextAlign.Center)
    }
}

@Composable
fun EnviadoScreen(onBackMenu: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.height(100.dp))
        Text("Enviado", fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Button(onClick = onBackMenu, modifier = Modifier.padding(top = 16.dp)) {
            Text("Ir al menú")
        }
    }
}

data class Record(
    val lote: String,
    val fecha: String,
    val operario: String,
    val kilos: String,
    val dimensiones: Map<String, String>
)

class QueueManager(private val context: Context) {
    private val prefs = context.getSharedPreferences("queue", Context.MODE_PRIVATE)

    fun isOnline(): Boolean {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun enqueue(record: Record) {
        val queue = JSONArray(prefs.getString("pending", "[]"))
        queue.put(record.toJson())
        prefs.edit().putString("pending", queue.toString()).apply()
    }

    fun sendNow(record: Record) {
        Toast.makeText(context, "Registro enviado", Toast.LENGTH_SHORT).show()
    }

    fun flushQueueIfOnline() {
        if (!isOnline()) return
        val queue = JSONArray(prefs.getString("pending", "[]"))
        if (queue.length() == 0) return
        for (i in 0 until queue.length()) {
            val obj = queue.getJSONObject(i)
            sendNow(obj.toRecord())
        }
        prefs.edit().putString("pending", "[]").apply()
    }

    fun observeNetwork(onConnected: () -> Unit): () -> Unit {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                onConnected()
            }
        }
        connectivityManager.registerNetworkCallback(NetworkRequest.Builder().build(), callback)
        return { connectivityManager.unregisterNetworkCallback(callback) }
    }
}

private fun Record.toJson(): JSONObject {
    val dims = JSONObject()
    dimensiones.forEach { (k, v) -> dims.put(k, v) }
    return JSONObject()
        .put("lote", lote)
        .put("fecha", fecha)
        .put("operario", operario)
        .put("kilos", kilos)
        .put("dimensiones", dims)
}

private fun JSONObject.toRecord(): Record {
    val dimsObj = getJSONObject("dimensiones")
    val dimsMap = mutableMapOf<String, String>()
    dimsObj.keys().forEach { key -> dimsMap[key] = dimsObj.getString(key) }
    return Record(
        lote = getString("lote"),
        fecha = getString("fecha"),
        operario = getString("operario"),
        kilos = getString("kilos"),
        dimensiones = dimsMap
    )
}
