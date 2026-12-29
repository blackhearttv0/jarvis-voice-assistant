package com.jarvis.assistant.wake

import android.content.Context
import org.vosk.Model
import java.io.File
import java.io.FileOutputStream

object VoskModelLoader {
    private const val ASSET_DIR = "model-en-us"
    private const val DEST_DIR = "vosk-model-en-us"
    private const val MARKER = ".unpacked_v1"

    fun loadModel(context: Context): Model? {
        val destDir = File(context.filesDir, DEST_DIR)
        val marker = File(destDir, MARKER)
        if (!marker.exists()) {
            destDir.deleteRecursively()
            destDir.mkdirs()
            val copied = copyAssetDir(context, ASSET_DIR, destDir)
            if (!copied) return null
            marker.createNewFile()
        }
        return try {
            Model(destDir.absolutePath)
        } catch (_: Exception) {
            null
        }
    }

    private fun copyAssetDir(context: Context, assetPath: String, destDir: File): Boolean {
        val list = context.assets.list(assetPath) ?: return false
        if (list.isEmpty()) return false
        for (name in list) {
            val childAsset = "$assetPath/$name"
            val childDest = File(destDir, name)
            val subList = context.assets.list(childAsset)
            if (!subList.isNullOrEmpty()) {
                childDest.mkdirs()
                copyAssetDir(context, childAsset, childDest)
            } else {
                context.assets.open(childAsset).use { input ->
                    FileOutputStream(childDest).use { output ->
                        input.copyTo(output)
                    }
                }
            }
        }
        return true
    }
}
