package com.yourname.stickermaker

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repo = StickerRepository(this)
        val processor = StickerProcessor(this)

        setContent {
            MaterialTheme {
                StickerMakerApp(repo, processor) { pack -> exportToWhatsApp(pack) }
            }
        }
    }

    private fun exportToWhatsApp(pack: StickerPack) {
        val intent = Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK").apply {
            putExtra("sticker_pack_id", pack.identifier)
            putExtra("sticker_pack_authority", BuildConfig.CONTENT_PROVIDER_AUTHORITY)
            putExtra("sticker_pack_name", pack.name)
        }
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "WhatsApp is not installed.", Toast.LENGTH_LONG).show()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StickerMakerApp(
    repo: StickerRepository,
    processor: StickerProcessor,
    onExportWhatsApp: (StickerPack) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var packs by remember { mutableStateOf(repo.loadPacks().toList()) }
    var activePackId by remember { mutableStateOf<String?>(null) }
    var showNewPackDialog by remember { mutableStateOf(false) }

    var rawBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var cutoutBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var removeBg by remember { mutableStateOf(true) }
    var caption by remember { mutableStateOf("") }
    var isProcessing by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isProcessing = true
                val bmp = processor.loadBitmapFromUri(uri)
                rawBitmap = bmp
                cutoutBitmap = bmp?.let { processor.removeBackground(it) }
                caption = ""
                isProcessing = false
            }
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Sticker Maker") }) },
        floatingActionButton = {
            if (rawBitmap == null) {
                FloatingActionButton(onClick = { showNewPackDialog = true }) {
                    Text("+ Pack", modifier = Modifier.padding(horizontal = 12.dp))
                }
            }
        }
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            if (rawBitmap != null) {
                val baseBmp = if (removeBg) (cutoutBitmap ?: rawBitmap!!) else rawBitmap!!
                val preview = remember(baseBmp, caption) {
                    processor.renderStickerBitmap(baseBmp, caption)
                }

                Column(
                    Modifier.fillMaxSize().padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Image(
                        bitmap = preview.asImageBitmap(),
                        contentDescription = "Sticker preview",
                        modifier = Modifier.size(260.dp).background(Color(0xFFE0E0E0))
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Auto Remove Background")
                        Spacer(Modifier.width(8.dp))
                        Switch(checked = removeBg, onCheckedChange = { removeBg = it })
                    }
                    OutlinedTextField(
                        value = caption,
                        onValueChange = { caption = it },
                        label = { Text("Caption (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedButton(onClick = { rawBitmap = null; cutoutBitmap = null }) {
                            Text("Cancel")
                        }
                        Button(onClick = {
                            val packId = activePackId ?: return@Button
                            val fileName = "sticker_${System.currentTimeMillis()}.webp"
                            processor.saveWebPSticker(preview, repo.getStickerFile(packId, fileName))
                            val trayFile = repo.getStickerFile(packId, "tray.png")
                            if (!trayFile.exists()) processor.saveTrayIcon(preview, trayFile)
                            repo.addStickerToPack(packId, fileName)
                            packs = repo.loadPacks().toList()
                            rawBitmap = null
                            cutoutBitmap = null
                            Toast.makeText(context, "Sticker saved!", Toast.LENGTH_SHORT).show()
                        }) { Text("Save Sticker") }
                    }
                }
            } else {
                if (packs.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Tap '+ Pack' to create your first sticker pack.")
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(packs, key = { it.identifier }) { pack ->
                            Card(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(pack.name, style = MaterialTheme.typography.titleMedium)
                                    Text("${pack.stickers.size}/30 stickers • ${pack.publisher}", style = MaterialTheme.typography.bodySmall)

                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(pack.stickers) { sticker ->
                                            AsyncImage(
                                                model = repo.getStickerFile(pack.identifier, sticker.imageFileName),
                                                contentDescription = null,
                                                modifier = Modifier.size(64.dp)
                                            )
                                        }
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            enabled = pack.stickers.size < 30,
                                            onClick = {
                                                activePackId = pack.identifier
                                                photoPicker.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            }
                                        ) { Text("+ Add Sticker") }

                                        Button(
                                            enabled = pack.stickers.size >= 3,
                                            onClick = { onExportWhatsApp(pack) }
                                        ) { Text("Add to WhatsApp") }
                                    }
                                    if (pack.stickers.size < 3) {
                                        Text(
                                            "Add at least 3 stickers to export to WhatsApp.",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (isProcessing) {
                Box(Modifier.fillMaxSize().background(Color(0x66000000)), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        }
    }

    if (showNewPackDialog) {
        var packName by remember { mutableStateOf("") }
        var publisher by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewPackDialog = false },
            title = { Text("New Sticker Pack") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = packName, onValueChange = { packName = it }, label = { Text("Pack Name") })
                    OutlinedTextField(value = publisher, onValueChange = { publisher = it }, label = { Text("Creator Name") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    repo.createPack(packName, publisher)
                    packs = repo.loadPacks().toList()
                    showNewPackDialog = false
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewPackDialog = false }) { Text("Cancel") }
            }
        )
    }
}
