package com.streamcap.mobile.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

const val FEEDBACK_QQ_GROUP_NUMBER = "1121475767"
const val FEEDBACK_QQ_GROUP_URL = "https://qm.qq.com/q/zv3lWJy9uo"

fun openFeedbackQqGroup(context: Context) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(FEEDBACK_QQ_GROUP_URL)))
    }.onFailure {
        Toast.makeText(context, "暂时无法打开 QQ 群链接", Toast.LENGTH_SHORT).show()
    }
}
