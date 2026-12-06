package com.yourname.stickermaker

import android.content.ContentProvider
import android.content.ContentValues
import android.content.UriMatcher
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor

class StickerContentProvider : ContentProvider() {

    companion object {
        private const val METADATA = "metadata"
        private const val STICKERS = "stickers"
        private const val STICKERS_ASSET = "stickers_asset"

        private const val CODE_METADATA = 1
        private const val CODE_METADATA_SINGLE = 2
        private const val CODE_STICKERS = 3
        private const val CODE_ASSET = 4

        private val PACK_COLUMNS = arrayOf(
            "sticker_pack_identifier",
            "sticker_pack_name",
            "sticker_pack_publisher",
            "sticker_pack_icon",
            "android_play_store_link",
            "ios_app_download_link",
            "sticker_pack_publisher_email",
            "sticker_pack_publisher_website",
            "privacy_policy_website",
            "license_agreement_website",
            "image_data_version",
            "whatsapp_will_not_cache_stickers",
            "animated_sticker_pack"
        )

        private val STICKER_COLUMNS = arrayOf(
            "sticker_file_name",
            "sticker_emoji",
            "sticker_accessibility_text"
        )
    }

    private val matcher = UriMatcher(UriMatcher.NO_MATCH)
    private lateinit var repo: StickerRepository

    override fun onCreate(): Boolean {
        val ctx = context ?: return false
        repo = StickerRepository(ctx)
        val authority = BuildConfig.CONTENT_PROVIDER_AUTHORITY
        matcher.addURI(authority, METADATA, CODE_METADATA)
        matcher.addURI(authority, "$METADATA/*", CODE_METADATA_SINGLE)
        matcher.addURI(authority, "$STICKERS/*", CODE_STICKERS)
        matcher.addURI(authority, "$STICKERS_ASSET/*/*", CODE_ASSET)
        return true
    }

    override fun query(
        uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?
    ): Cursor? {
        return when (matcher.match(uri)) {
            CODE_METADATA -> buildPacksCursor(repo.loadPacks())
            CODE_METADATA_SINGLE -> {
                val id = uri.lastPathSegment
                buildPacksCursor(repo.loadPacks().filter { it.identifier == id })
            }
            CODE_STICKERS -> {
                val id = uri.lastPathSegment
                val pack = repo.loadPacks().find { it.identifier == id }
                val cursor = MatrixCursor(STICKER_COLUMNS)
                pack?.stickers?.forEach { s ->
                    cursor.addRow(arrayOf(s.imageFileName, s.emojis.joinToString(","), s.accessibilityText))
                }
                cursor
            }
            else -> null
        }
    }

    private fun buildPacksCursor(packs: List<StickerPack>): Cursor {
        val cursor = MatrixCursor(PACK_COLUMNS)
        packs.forEach { p ->
            cursor.addRow(
                arrayOf(
                    p.identifier, p.name, p.publisher, p.trayImageFile,
                    "", "", "", "", "", "",
                    p.imageDataVersion.toString(), 1, 0
                )
            )
        }
        return cursor
    }

    override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor? {
        if (matcher.match(uri) != CODE_ASSET) return null
        val segments = uri.pathSegments
        if (segments.size < 3) return null
        val file = repo.getStickerFile(segments[1], segments[2])
        if (!file.exists()) return null
        val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        return AssetFileDescriptor(pfd, 0, AssetFileDescriptor.UNKNOWN_LENGTH)
    }

    override fun getType(uri: Uri): String? {
        val authority = BuildConfig.CONTENT_PROVIDER_AUTHORITY
        return when (matcher.match(uri)) {
            CODE_METADATA -> "vnd.android.cursor.dir/vnd.$authority.$METADATA"
            CODE_METADATA_SINGLE -> "vnd.android.cursor.item/vnd.$authority.$METADATA"
            CODE_STICKERS -> "vnd.android.cursor.dir/vnd.$authority.$STICKERS"
            CODE_ASSET -> if (uri.lastPathSegment?.endsWith(".png") == true) "image/png" else "image/webp"
            else -> null
        }
    }

    override fun insert(uri: Uri, values: ContentValues?) = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
}
