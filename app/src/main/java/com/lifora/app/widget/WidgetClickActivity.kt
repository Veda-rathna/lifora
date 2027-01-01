package com.lifora.app.widget

import com.lifora.app.platform.LINK_SCHEME
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import com.lifora.app.MainActivity
import com.lifora.app.widget.WidgetReceiver.Companion.putAct

/**
 * Taps on the rows of a list widget. Android allows a list only one target for all its taps, and only an activity may open
 * the app, so this one (it never shows anything) passes the tap on: a tick to [WidgetReceiver], anything else to the app.
 */
class WidgetClickActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val act = WidgetReceiver.read(intent)
        val link = intent.getStringExtra(LINK)
        if (act != null) sendBroadcast(Intent(this, WidgetReceiver::class.java).setAction(WidgetReceiver.TICK).addFlags(Intent.FLAG_RECEIVER_FOREGROUND).putAct(act))
        else if (link != null) startActivity(open(this, link))
        finish()
    }

    companion object {
        const val LINK = "link"

        /** Opens the app on [link], in the form launcher shortcuts use ("tab=money&focus=bills"). */
        fun open(ctx: Context, link: String): Intent =
            Intent(Intent.ACTION_VIEW, Uri.parse("$LINK_SCHEME://open?$link")).setClass(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
