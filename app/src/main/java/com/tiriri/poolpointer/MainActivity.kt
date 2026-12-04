
package com.tiriri.poolpointer

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.graphics.Color
import android.widget.Toast

class MainActivity : Activity() {

    private val captureRequest = 1001

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28, 24, 28, 24)
            setBackgroundColor(Color.rgb(8, 48, 38))
        }

        val title = TextView(this).apply {
            text = "TIRIRI POOL POINTER"
            textSize = 25f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        val info = TextView(this).apply {
            text = "Floating aiming assistant for TuchezePool"
            textSize = 17f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        val permission = Button(this).apply {
            text = "Allow display over other apps"
            setOnClickListener {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                )
            }
        }

        val start = Button(this).apply {
            text = "Start Pointer"
            setOnClickListener {
                if (Settings.canDrawOverlays(this@MainActivity)) {
                    val manager = getSystemService(
                        MEDIA_PROJECTION_SERVICE
                    ) as MediaProjectionManager

                    startActivityForResult(
                        manager.createScreenCaptureIntent(),
                        captureRequest
                    )
                } else {
                    permission.performClick()
                }
            }
        }

        root.addView(title)
        root.addView(info)
        root.addView(permission)
        root.addView(start)

        setContentView(root)
    }

    @Deprecated("Deprecated in Android API")
    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?
    ) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == captureRequest) {
            if (resultCode == RESULT_OK && data != null) {
                val serviceIntent = Intent(
                    this,
                    PointerService::class.java
                ).apply {
                    putExtra("captureResultCode", resultCode)
                    putExtra("captureData", data)
                }

                startService(serviceIntent)
                finish()
            } else {
                Toast.makeText(
                    this,
                    "Screen capture permission is required",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }
}
