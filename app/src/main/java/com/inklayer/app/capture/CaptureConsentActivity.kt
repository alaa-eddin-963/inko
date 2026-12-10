package com.inklayer.app.capture

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle

/**
 * Invisible activity whose only job is to host the system's "Start screen capture?" consent
 * dialog, which the Android MediaProjection API requires an Activity (not a Service) to trigger.
 * Android 14+ shows this dialog every time capture is requested; there is no supported way to
 * silently reuse an earlier grant, and InkLayer does not attempt to.
 */
class CaptureConsentActivity : Activity() {

    private val strokesJson: String by lazy { intent.getStringExtra(EXTRA_STROKES_JSON) ?: "[]" }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val manager = getSystemService(MediaProjectionManager::class.java)
        startActivityForResult(manager.createScreenCaptureIntent(), REQUEST_CODE)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_CODE && resultCode == RESULT_OK && data != null) {
            val serviceIntent = Intent(this, ScreenCaptureService::class.java).apply {
                putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, resultCode)
                putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, data)
                putExtra(ScreenCaptureService.EXTRA_STROKES_JSON, strokesJson)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent)
            } else {
                startService(serviceIntent)
            }
        }
        finish()
    }

    companion object {
        const val EXTRA_STROKES_JSON = "strokes_json"
        private const val REQUEST_CODE = 42
    }
}
