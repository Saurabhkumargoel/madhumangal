package com.madhumangal.assist

import android.app.assist.AssistContent
import android.app.assist.AssistStructure
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import com.madhumangal.MainActivity

/**
 * Session service for system Digital Assistant invocations (home button hold / corner swipe).
 * Extracts visible AssistStructure text when available and launches Madhumangal Listen Mode.
 */
class MadhumangalVoiceInteractionSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession {
        return MadhumangalVoiceInteractionSession(this)
    }
}

class MadhumangalVoiceInteractionSession(
    context: Context
) : VoiceInteractionSession(context) {

    override fun onHandleAssist(
        data: Bundle?,
        structure: AssistStructure?,
        content: AssistContent?
    ) {
        super.onHandleAssist(data, structure, content)
        val extractedText = structure?.let { extractAssistText(it) }.orEmpty()
        val intent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_ASSIST
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(EXTRA_ASSIST_LAUNCH, true)
            if (extractedText.isNotBlank()) {
                putExtra(EXTRA_ASSIST_TEXT, extractedText)
            }
        }
        context.startActivity(intent)
        finish()
    }

    companion object {
        const val EXTRA_ASSIST_LAUNCH = "com.madhumangal.EXTRA_ASSIST_LAUNCH"
        const val EXTRA_ASSIST_TEXT = "com.madhumangal.EXTRA_ASSIST_TEXT"
        private const val MAX_ASSIST_CHARS = 4000

        internal fun extractAssistText(structure: AssistStructure): String {
            val sb = StringBuilder()
            for (i in 0 until structure.windowNodeCount) {
                if (sb.length >= MAX_ASSIST_CHARS) break
                val root = structure.getWindowNodeAt(i).rootViewNode ?: continue
                appendNodeText(root, sb)
            }
            return sb.toString().trim()
        }

        private fun appendNodeText(node: AssistStructure.ViewNode, sb: StringBuilder) {
            if (sb.length >= MAX_ASSIST_CHARS) return
            val text = node.text?.toString()?.trim()
            if (!text.isNullOrEmpty()) {
                if (sb.isNotEmpty()) sb.append('\n')
                val remaining = MAX_ASSIST_CHARS - sb.length
                sb.append(if (text.length > remaining) text.substring(0, remaining) else text)
            }
            for (i in 0 until node.childCount) {
                if (sb.length >= MAX_ASSIST_CHARS) break
                appendNodeText(node.getChildAt(i), sb)
            }
        }
    }
}
