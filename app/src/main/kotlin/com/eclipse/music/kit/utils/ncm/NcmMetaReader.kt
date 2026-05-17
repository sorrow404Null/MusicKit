package com.eclipse.music.kit.utils.ncm

import android.content.Context
import android.net.Uri
import com.eclipse.music.kit.utils.AesUtils.aesDecrypt
import com.eclipse.music.kit.utils.AesUtils.toIntLE
import com.eclipse.music.kit.utils.ncm.data.NCMMetadata
import kotlinx.serialization.json.Json
import kotlin.experimental.xor
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

object NcmMetaReader {
    private const val MAGIC = "CTENFDAM"
    private val META_KEY = byteArrayOf(
        0x23, 0x31, 0x34, 0x6C, 0x6A, 0x6B, 0x5F, 0x21,
        0x5C, 0x5D, 0x26, 0x30, 0x55, 0x3C, 0x27, 0x28
    )
    private val json = Json { ignoreUnknownKeys = true }

    @OptIn(ExperimentalEncodingApi::class)
    fun readMeta(context: Context, uri: Uri): NCMMetadata? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val magic = ByteArray(8).also(input::read)
            if (String(magic) != MAGIC) return null

            input.skip(2)

            val rc4KeyEncSize = ByteArray(4).also { input.read(it) }.toIntLE()
            input.skip(rc4KeyEncSize.toLong())

            val metadataSize = ByteArray(4).also { input.read(it) }.toIntLE()
            val metadataBytes = ByteArray(metadataSize).also { input.read(it) }.apply {
                indices.forEach { this[it] = this[it] xor 0x63 }
            }

            val decryptedMeta = aesDecrypt(
                Base64.decode(metadataBytes, 22, metadataBytes.size),
                META_KEY
            )

            json.decodeFromString<NCMMetadata>(String(decryptedMeta.copyOfRange(6, decryptedMeta.size)))
        }
    }.getOrNull()

    fun readCover(
        context: Context,
        uri: Uri
    ): ByteArray? = context.contentResolver
        .openInputStream(uri)
        ?.use { input ->

            fun readIntLE(): Int =
                ByteArray(4).also { input.read(it) }.toIntLE()

            val magic = ByteArray(8).also(input::read)
            if (String(magic) != MAGIC) return null

            input.skip(2)

            input.skip(readIntLE().toLong())
            input.skip(readIntLE().toLong())

            input.skip(5)

            input.skip(4)

            val coverSize = readIntLE()
            if (coverSize <= 0) return null

            ByteArray(coverSize).also(input::read)
        }
}
