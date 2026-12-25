package com.example.ui.util

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object ProductImageHelper {

    suspend fun saveCustomProductImage(
        context: Context,
        productId: Long,
        sourceUri: Uri
    ): String? = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.filesDir, "product_images").apply { mkdirs() }
            // Use timestamp suffix so Compose remembers/reloads immediately on replacement
            val targetFile = File(dir, "product_${productId}_${System.currentTimeMillis()}.jpg")
            // Clean up older copies for this product
            dir.listFiles()?.forEach { f ->
                if (f.name.startsWith("product_${productId}_")) f.delete()
            }
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                targetFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            targetFile.absolutePath
        }.getOrNull()
    }

    suspend fun clearCustomProductImage(context: Context, productId: Long) = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "product_images")
        dir.listFiles()?.forEach { f ->
            if (f.name.startsWith("product_${productId}_")) f.delete()
        }
    }
}

@Composable
fun ProductThumbImage(
    sku: String,
    customImagePath: String?,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val customBitmap = remember(customImagePath) {
        if (!customImagePath.isNullOrBlank()) {
            val file = File(customImagePath)
            if (file.exists()) {
                runCatching { BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap() }.getOrNull()
            } else null
        } else null
    }

    if (customBitmap != null) {
        Image(
            bitmap = customBitmap,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier
        )
    } else {
        Image(
            painter = painterResource(id = FormatUtils.productImageRes(sku)),
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier
        )
    }
}
