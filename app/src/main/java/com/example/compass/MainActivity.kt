package com.example.compass // <-- Ise apne project ke package name se match kar lein

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    SecretCompassApp()
                }
            }
        }
    }
}

@Composable
fun SecretCompassApp() {
    var isVaultOpen by remember { mutableStateOf(false) }

    if (isVaultOpen) {
        VaultScreen(onLock = { isVaultOpen = false })
    } else {
        CompassScreen(onUnlockVault = { isVaultOpen = true })
    }
}

// ==================== 1. COMPASS SCREEN ====================
@Composable
fun CompassScreen(onUnlockVault: () -> Unit) {
    val context = LocalContext.current
    var azimuth by remember { mutableFloatStateOf(0f) }

    // Secret 3-Tap Trigger variables
    var tapCount by remember { mutableIntStateOf(0) }
    var lastTapTime by remember { mutableLongStateOf(0L) }
    var showPasswordDialog by remember { mutableStateOf(false) }

    // Sensor Setup for Real Compass
    DisposableEffect(Unit) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
                    val rotationMatrix = FloatArray(9)
                    SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                    val orientation = FloatArray(3)
                    SensorManager.getOrientation(rotationMatrix, orientation)
                    val degree = (Math.toDegrees(orientation[0].toDouble()).toFloat() + 360) % 360
                    azimuth = degree
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }

        if (rotationSensor != null) {
            sensorManager.registerListener(listener, rotationSensor, SensorManager.SENSOR_DELAY_UI)
        }

        onDispose {
            sensorManager.unregisterListener(listener)
        }
    }

    val directionText = when (azimuth.roundToInt()) {
        in 338..360, in 0..22 -> "N"
        in 23..67 -> "NE"
        in 68..112 -> "E"
        in 113..157 -> "SE"
        in 158..202 -> "S"
        in 203..247 -> "SW"
        in 248..292 -> "W"
        else -> "NW"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF121212))
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "COMPASS",
            color = Color.LightGray,
            fontSize = 20.sp,
            letterSpacing = 4.sp,
            modifier = Modifier.padding(top = 24.dp)
        )

        // Compass Dial
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(300.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val radius = size.minDimension / 2
                val center = Offset(size.width / 2, size.height / 2)

                // Outer ring
                drawCircle(
                    color = Color.DarkGray,
                    radius = radius,
                    style = Stroke(width = 6f)
                )

                // Rotate needle opposite to azimuth
                rotate(degrees = -azimuth, pivot = center) {
                    // North Red Needle
                    val northPath = Path().apply {
                        moveTo(center.x, center.y - radius + 25f)
                        lineTo(center.x - 20f, center.y)
                        lineTo(center.x + 20f, center.y)
                        close()
                    }
                    drawPath(northPath, color = Color.Red)

                    // South White Needle
                    val southPath = Path().apply {
                        moveTo(center.x, center.y + radius - 25f)
                        lineTo(center.x - 20f, center.y)
                        lineTo(center.x + 20f, center.y)
                        close()
                    }
                    drawPath(southPath, color = Color.White)
                }
            }

            // Direction Labels
            Text("N", color = Color.Red, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp))
            Text("S", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp))
            Text("W", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterStart).padding(start = 12.dp))
            Text("E", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.CenterEnd).padding(end = 12.dp))

            // SECRET TRIGGER AREA: Center Circle (3 baar jaldi tap karein)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(90.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF1E1E1E))
                    .clickable {
                        val now = System.currentTimeMillis()
                        if (now - lastTapTime < 1200) {
                            tapCount++
                        } else {
                            tapCount = 1
                        }
                        lastTapTime = now

                        if (tapCount >= 3) {
                            tapCount = 0
                            showPasswordDialog = true
                        }
                    }
            ) {
                Text(
                    text = "${azimuth.roundToInt()}° $directionText",
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Text(
            text = "Keep device flat for accuracy",
            color = Color.Gray,
            fontSize = 13.sp,
            modifier = Modifier.padding(bottom = 24.dp)
        )
    }

    if (showPasswordDialog) {
        PasswordDialog(
            onDismiss = { showPasswordDialog = false },
            onSuccess = {
                showPasswordDialog = false
                onUnlockVault()
            }
        )
    }
}

// ==================== 2. PASSWORD DIALOG ====================
@Composable
fun PasswordDialog(onDismiss: () -> Unit, onSuccess: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("secret_vault_prefs", Context.MODE_PRIVATE) }
    val savedPin = remember { prefs.getString("vault_pin", "1234") ?: "1234" }

    var inputPin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Enter Secret PIN") },
        text = {
            Column {
                OutlinedTextField(
                    value = inputPin,
                    onValueChange = { inputPin = it; errorMsg = "" },
                    label = { Text("Password / PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true
                )
                if (errorMsg.isNotEmpty()) {
                    Text(errorMsg, color = Color.Red, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (inputPin == savedPin) {
                    onSuccess()
                } else {
                    errorMsg = "Galat password!"
                }
            }) {
                Text("Unlock")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

// ==================== 3. PRIVATE VAULT SCREEN ====================
@Composable
fun VaultScreen(onLock: () -> Unit) {
    val context = LocalContext.current
    val tabs = listOf("Notes", "Photos", "Videos", "Files")
    var selectedTab by remember { mutableIntStateOf(0) }
    var showChangePinDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1F1F1F))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Secret Vault", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Row {
                    TextButton(onClick = { showChangePinDialog = true }) {
                        Text("Change PIN", color = Color.Cyan)
                    }
                    Button(
                        onClick = onLock,
                        colors = ButtonDefaults.buttonColors(containerColor = Color.Red)
                    ) {
                        Text("Lock", color = Color.White)
                    }
                }
            }
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            TabRow(selectedTabIndex = selectedTab) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = { Text(title) }
                    )
                }
            }

            when (selectedTab) {
                0 -> NotesSection(context)
                1 -> MediaVaultSection(context, folderName = "vault_photos", mimeType = "image/*", type = "photo")
                2 -> MediaVaultSection(context, folderName = "vault_videos", mimeType = "video/*", type = "video")
                3 -> MediaVaultSection(context, folderName = "vault_files", mimeType = "*/*", type = "file")
            }
        }
    }

    if (showChangePinDialog) {
        ChangePinDialog(onDismiss = { showChangePinDialog = false })
    }
}

// ==================== 4. NOTES SECTION ====================
@Composable
fun NotesSection(context: Context) {
    val notesDir = remember { File(context.filesDir, "vault_notes").apply { mkdirs() } }
    var noteFiles by remember { mutableStateOf(notesDir.listFiles()?.sortedByDescending { it.lastModified() } ?: emptyList()) }
    var showAddDialog by remember { mutableStateOf(false) }
    var viewingNote by remember { mutableStateOf<File?>(null) }

    fun refreshNotes() {
        noteFiles = notesDir.listFiles()?.sortedByDescending { it.lastModified() } ?: emptyList()
    }

    Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        if (noteFiles.isEmpty()) {
            Text("Koi secret note nahi hai. '+' par click karein.", color = Color.Gray, modifier = Modifier.align(Alignment.Center))
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(noteFiles) { file ->
                    val lines = file.readLines()
                    val title = lines.firstOrNull() ?: "Untitled"
                    val preview = lines.drop(1).joinToString(" ").take(60)

                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { viewingNote = file },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Text(preview, color = Color.Gray, fontSize = 13.sp)
                            }
                            TextButton(onClick = {
                                file.delete()
                                refreshNotes()
                            }) {
                                Text("Delete", color = Color.Red)
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showAddDialog = true },
            modifier = Modifier.align(Alignment.BottomEnd)
        ) {
            Text("+", fontSize = 24.sp)
        }
    }

    if (showAddDialog) {
        var title by remember { mutableStateOf("") }
        var content by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("New Secret Note") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") })
                    OutlinedTextField(value = content, onValueChange = { content = it }, label = { Text("Write note...") }, minLines = 4)
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (title.isNotBlank() || content.isNotBlank()) {
                        val file = File(notesDir, "note_${System.currentTimeMillis()}.txt")
                        file.writeText("${title.ifBlank { "Untitled" }}\n$content")
                        refreshNotes()
                    }
                    showAddDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancel") }
            }
        )
    }

    viewingNote?.let { file ->
        val lines = file.readLines()
        AlertDialog(
            onDismissRequest = { viewingNote = null },
            title = { Text(lines.firstOrNull() ?: "Note") },
            text = { Text(lines.drop(1).joinToString("\n")) },
            confirmButton = {
                Button(onClick = { viewingNote = null }) { Text("Close") }
            }
        )
    }
}

// ==================== 5. PHOTOS / VIDEOS / FILES SECTION ====================
@Composable
fun MediaVaultSection(context: Context, folderName: String, mimeType: String, type: String) {
    val dir = remember(folderName) { File(context.filesDir, folderName).apply { mkdirs() } }
    var files by remember(folderName) { mutableStateOf(dir.listFiles()?.sortedByDescending { it.lastModified() } ?: emptyList()) }
    var selectedFileToView by remember { mutableStateOf<File?>(null) }
    var fileToExport by remember { mutableStateOf<File?>(null) }

    fun refresh() {
        files = dir.listFiles()?.sortedByDescending { it.lastModified() } ?: emptyList()
    }

    // Import File Launcher
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let {
            val fileName = getFileNameFromUri(context, it) ?: "${type}_${System.currentTimeMillis()}"
            val destFile = File(dir, "${System.currentTimeMillis()}_$fileName")
            context.contentResolver.openInputStream(it)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            }
            refresh()
            Toast.makeText(context, "Vault mein save ho gaya! (Original ko gallery se delete kar sakte hain)", Toast.LENGTH_LONG).show()
        }
    }

    // Export / Restore File Launcher
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri: Uri? ->
        uri?.let { destUri ->
            fileToExport?.let { srcFile ->
                context.contentResolver.openOutputStream(destUri)?.use { output ->
                    srcFile.inputStream().use { input ->
                        input.copyTo(output)
                    }
                }
                Toast.makeText(context, "File restore/export ho gayi!", Toast.LENGTH_SHORT).show()
            }
        }
        fileToExport = null
    }

    Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        if (files.isEmpty()) {
            Text("Koi hidden $type nahi hai. '+' dabakar add karein.", color = Color.Gray, modifier = Modifier.align(Alignment.Center))
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(files) { file ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (type == "photo" || type == "video") {
                                    selectedFileToView = file
                                } else {
                                    Toast.makeText(context, "Export button se is file ko open/restore karein", Toast.LENGTH_SHORT).show()
                                }
                            },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp).fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(file.n
