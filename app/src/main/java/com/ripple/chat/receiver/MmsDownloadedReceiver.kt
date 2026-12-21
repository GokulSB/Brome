package com.ripple.chat.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.ripple.chat.sms.MmsPduHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MmsDownloadedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != "com.ripple.chat.ACTION_MMS_DOWNLOADED") return
        val filePath = intent.getStringExtra("mms_file_path") ?: return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                MmsPduHelper.ingestDownloadedMmsFile(context, filePath)
            } finally {
                pending.finish()
            }
        }
    }
}
