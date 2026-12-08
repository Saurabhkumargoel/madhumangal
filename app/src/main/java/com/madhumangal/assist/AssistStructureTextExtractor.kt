package com.madhumangal.assist

import android.app.assist.AssistStructure
import android.view.View

/**
 * Extracts flat text summaries and positioned [DetectedTextBlock]s from an Android
 * [AssistStructure] tree without proprietary libraries.
 */
object AssistStructureTextExtractor {

    private const val MAX_ASSIST_CHARS = 4000
    private const val MAX_BLOCKS = 120

    fun extractBlocks(
        structure: AssistStructure,
        screenWidth: Int,
        screenHeight: Int
    ): List<DetectedTextBlock> {
        val out = mutableListOf<DetectedTextBlock>()
        for (i in 0 until structure.windowNodeCount) {
            if (out.size >= MAX_BLOCKS) break
            val windowNode = structure.getWindowNodeAt(i)
            val root = windowNode.rootViewNode ?: continue
            collectViewNodeBlocks(
                node = root,
                parentLeft = windowNode.left,
                parentTop = windowNode.top,
                screenWidth = screenWidth,
                screenHeight = screenHeight,
                out = out
            )
        }
        return ScreenCoordinateScaler.deduplicateTextBlocks(out)
    }

    fun extractFlatText(structure: AssistStructure): String {
        val sb = StringBuilder()
        for (i in 0 until structure.windowNodeCount) {
            if (sb.length >= MAX_ASSIST_CHARS) break
            val root = structure.getWindowNodeAt(i).rootViewNode ?: continue
            appendNodeText(root, sb)
        }
        return sb.toString().trim()
    }

    private fun collectViewNodeBlocks(
        node: AssistStructure.ViewNode,
        parentLeft: Int,
        parentTop: Int,
        screenWidth: Int,
        screenHeight: Int,
        out: MutableList<DetectedTextBlock>
    ) {
        if (out.size >= MAX_BLOCKS) return
        val absLeft = parentLeft + node.left
        val absTop = parentTop + node.top
        val visible = node.visibility == View.VISIBLE

        if (visible && node.width > 0 && node.height > 0) {
            val rawText = node.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                ?: if (node.childCount == 0) {
                    node.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                } else null

            if (rawText != null) {
                val left = absLeft.coerceIn(0, screenWidth).toFloat()
                val top = absTop.coerceIn(0, screenHeight).toFloat()
                val right = (absLeft + node.width).coerceIn(0, screenWidth).toFloat()
                val bottom = (absTop + node.height).coerceIn(0, screenHeight).toFloat()
                val box = ScreenBox(left, top, right, bottom)
                if (box.width >= 4f && box.height >= 4f) {
                    out.add(
                        DetectedTextBlock(
                            text = rawText,
                            bounds = box,
                            source = TextBlockSource.ASSIST_STRUCTURE
                        )
                    )
                }
            }
        }

        val childOriginLeft = absLeft - node.scrollX
        val childOriginTop = absTop - node.scrollY
        for (i in 0 until node.childCount) {
            collectViewNodeBlocks(
                node = node.getChildAt(i),
                parentLeft = childOriginLeft,
                parentTop = childOriginTop,
                screenWidth = screenWidth,
                screenHeight = screenHeight,
                out = out
            )
        }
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
