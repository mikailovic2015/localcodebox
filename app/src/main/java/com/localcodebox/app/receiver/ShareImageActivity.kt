package com.localcodebox.app.receiver

import android.app.Activity
import android.content.Intent
import android.os.Bundle

class ShareImageActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent?.takeIf { it.action == Intent.ACTION_SEND }?.getParcelableExtra<android.net.Uri>(Intent.EXTRA_STREAM)
        val next = Intent(this, com.localcodebox.app.MainActivity::class.java).putExtra("shared_image", uri?.toString())
        if (uri != null) { next.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION); next.clipData = android.content.ClipData.newRawUri("Shared image", uri) }
        startActivity(next)
        finish()
    }
}
