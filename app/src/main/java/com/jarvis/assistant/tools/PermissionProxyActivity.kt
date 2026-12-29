package com.jarvis.assistant.tools

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class PermissionProxyActivity : Activity() {
    companion object {
        const val EXTRA_PERMISSION = "permission"
        var onResult: ((Boolean) -> Unit)? = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val perm = intent.getStringExtra(EXTRA_PERMISSION)
        if (perm.isNullOrBlank()) {
            onResult?.invoke(false)
            finish()
            return
        }
        if (ContextCompat.checkSelfPermission(this, perm) == PackageManager.PERMISSION_GRANTED) {
            onResult?.invoke(true)
            finish()
        } else {
            ActivityCompat.requestPermissions(this, arrayOf(perm), 42)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        val granted = grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED
        onResult?.invoke(granted)
        onResult = null
        finish()
    }
}
