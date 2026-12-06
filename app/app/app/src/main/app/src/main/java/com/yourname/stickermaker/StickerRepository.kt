package com.yourname.stickermaker

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File
import java.util.UUID

data class StickerItem(
    val imageFileName: String,
    val emojis: List<String> = listOf("😀"),
    val accessibilityText: String = "Custom sticker"
)

data class StickerPack(
    val identifier: String,
    val name: String,
    val publisher: String,
    val trayImageFile: String = "tray.png",
    var imageDataVersion: Int = 1,
    val stickers: MutableList<StickerItem> = mutableListOf()
)

class StickerRepository(private val context: Context) {
    private val gson = Gson()
    private val metaFile = File(context.filesDir, "packs.json")

    fun getPackDir(packId: String): File =
        File(context.filesDir, "stickers/$packId").apply { mkdirs() }

    fun getStickerFile(packId: String, fileName: String): File =
        File(getPackDir(packId), fileName)

    fun loadPacks(): MutableList<StickerPack> {
        if (!metaFile.exists()) return mutableListOf()
        val type = object : TypeToken<MutableList<StickerPack>>() {}.type
        return gson.fromJson(metaFile.readText(), type) ?: mutableListOf()
    }

    fun savePacks(packs: List<StickerPack>) {
        metaFile.writeText(gson.toJson(packs))
    }

    fun createPack(name: String, publisher: String): StickerPack {
        val packs = loadPacks()
        val pack = StickerPack(
            identifier = "pack_${UUID.randomUUID().toString().take(8)}",
            name = name.trim().ifBlank { "My Stickers" },
            publisher = publisher.trim().ifBlank { "Sticker Maker" }
        )
        packs.add(0, pack)
        savePacks(packs)
        return pack
    }

    fun addStickerToPack(packId: String, fileName: String) {
        val packs = loadPacks()
        val pack = packs.find { it.identifier == packId } ?: return
        pack.stickers.add(StickerItem(imageFileName = fileName))
        pack.imageDataVersion += 1
        savePacks(packs)
    }
}
