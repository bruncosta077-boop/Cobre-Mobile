package app.cobre.mobile

import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.util.Size
import java.io.File
import java.io.FileNotFoundException
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Entrega capas pequenas ao painel do carro, que não consegue abrir os arquivos do Cobre.
 * Só leitura. Cada endereço é assinado por esta instalação: outro app não consegue adivinhar nem listar capas.
 */
class CoverProvider : ContentProvider() {
    override fun onCreate() = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val context = context ?: throw FileNotFoundException()
        val (kind, id, signature) = uri.pathSegments.takeIf { it.size == 3 && mode == "r" } ?: throw FileNotFoundException()
        if (signature != sign(context, "$kind/$id")) throw FileNotFoundException()
        val folder = File(context.cacheDir, "capas-carro").apply { mkdirs() }
        val file = File(folder, "$signature.jpg")
        if (!file.isFile || file.length() == 0L) {
            val bitmap = runCatching { load(context, kind, id) }.getOrNull() ?: throw FileNotFoundException()
            val temporary = File.createTempFile("capa", null, folder)
            temporary.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            if (!temporary.renameTo(file)) { temporary.delete(); throw FileNotFoundException() }
            folder.listFiles().orEmpty().takeIf { it.size > MAX_FILES }?.sortedBy(File::lastModified)?.take(MAX_FILES / 4)?.forEach(File::delete)
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    private fun load(context: Context, kind: String, id: String): Bitmap? = when (kind) {
        LOCAL -> context.contentResolver.loadThumbnail(
            ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id.toLong()), Size(EDGE, EDGE), null)
        OFFLINE -> File(File(context.filesDir, "offline-audio"), id).takeIf { OfflineTrackStore.AUDIO_FILE_NAME.matches(id) && it.isFile }?.let { file ->
            val reader = MediaMetadataRetriever()
            try { reader.setDataSource(file.path); reader.embeddedPicture } finally { reader.release() }
        }?.let(::small)
        else -> null
    }

    private fun small(bytes: ByteArray): Bitmap? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        options.inSampleSize = sampleSize(options.outWidth, options.outHeight, EDGE * 2)
        options.inJustDecodeBounds = false
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    override fun getType(uri: Uri) = "image/jpeg"
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, order: String?) = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?) = 0

    companion object {
        private const val LOCAL = "celular"
        private const val OFFLINE = "baixada"
        private const val EDGE = 320
        private const val MAX_FILES = 400
        @Volatile private var key: ByteArray? = null

        /** Endereço da capa, ou nulo quando a faixa só existe no computador. */
        fun uri(context: Context, track: Track): Uri? {
            val (kind, id) = when {
                track.uri.scheme == "content" && track.uri.authority == MediaStore.AUTHORITY -> LOCAL to (track.uri.lastPathSegment ?: return null)
                track.uri.scheme == "file" -> OFFLINE to (track.uri.lastPathSegment ?: return null)
                else -> return null
            }
            return Uri.Builder().scheme("content").authority(context.packageName + ".capas")
                .appendPath(kind).appendPath(id).appendPath(sign(context, "$kind/$id")).build()
        }

        private fun sign(context: Context, value: String): String = Mac.getInstance("HmacSHA256").run {
            init(SecretKeySpec(secret(context), "HmacSHA256"))
            doFinal(value.toByteArray()).take(16).joinToString("") { "%02x".format(it) }
        }

        private fun secret(context: Context): ByteArray = key ?: synchronized(this) {
            key ?: run {
                val file = File(context.noBackupFilesDir, "capas.key")
                val saved = runCatching { file.readBytes() }.getOrNull()?.takeIf { it.size == 32 }
                (saved ?: ByteArray(32).also { SecureRandom().nextBytes(it); file.writeBytes(it) }).also { key = it }
            }
        }
    }
}
