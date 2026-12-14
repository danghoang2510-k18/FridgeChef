package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.LruCache
import com.example.R
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream
import java.util.UUID
import kotlin.math.max

class PhotoRepository(private val context: Context) {
    companion object {
        const val PHOTO_PREFIX = "firestore-photo://"
        private const val MAX_PHOTO_BYTES = 120_000
        private val cache = object : LruCache<String, ByteArray>(8 * 1024 * 1024) {
            override fun sizeOf(key: String, value: ByteArray) = value.size
        }
    }

    private val db get() = FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))

    suspend fun download(key: String): ByteArray? {
        cache.get(key)?.let { return it }
        val id = key.removePrefix(PHOTO_PREFIX)
        require(id.matches(Regex("^[a-zA-Z0-9_-]{1,128}$")))
        val bytes = db.collection("shared_photos").document(id).get().await().getBlob("image")?.toBytes()
        if (bytes != null) cache.put(key, bytes)
        return bytes
    }

    suspend fun upload(uri: Uri, public: Boolean = true): String {
        val uid = requireNotNull(FirebaseAuth.getInstance().currentUser?.uid) { "Vui lòng đăng nhập trước khi đăng ảnh." }
        val bytes = withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            val bitmap = if (Build.VERSION.SDK_INT >= 28) {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val scale = (960f / max(info.size.width, info.size.height)).coerceAtMost(1f)
                    decoder.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
                }
            } else {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
                val options = BitmapFactory.Options().apply {
                    inSampleSize = 1
                    while (max(bounds.outWidth, bounds.outHeight) / inSampleSize > 960) inSampleSize *= 2
                }
                requireNotNull(resolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, options) }) { "Không đọc được ảnh đã chọn." }
            }
            var current = bitmap
            try {
                var quality = 82
                var encoded: ByteArray
                while (true) {
                    encoded = ByteArrayOutputStream().use { output ->
                        check(current.compress(Bitmap.CompressFormat.JPEG, quality, output)) { "Không xử lý được ảnh." }
                        output.toByteArray()
                    }
                    if (encoded.size <= MAX_PHOTO_BYTES) break
                    if (quality > 45) quality -= 12 else {
                        require(max(current.width, current.height) > 240) { "Ảnh quá phức tạp. Vui lòng chọn ảnh khác." }
                        val smaller = Bitmap.createScaledBitmap(current, (current.width * 0.75f).toInt().coerceAtLeast(1),
                            (current.height * 0.75f).toInt().coerceAtLeast(1), true)
                        if (current !== bitmap) current.recycle()
                        current = smaller
                        quality = 70
                    }
                }
                encoded
            } finally {
                if (current !== bitmap) current.recycle()
                bitmap.recycle()
            }
        }
        val id = UUID.randomUUID().toString()
        withTimeout(60_000) {
            db.collection("shared_photos").document(id).set(mapOf(
                "userId" to uid, "image" to Blob.fromBytes(bytes),
                "contentType" to "image/jpeg", "createdAt" to FieldValue.serverTimestamp(), "public" to public
            )).await()
        }
        val key = PHOTO_PREFIX + id
        cache.put(key, bytes)
        return key
    }
}
