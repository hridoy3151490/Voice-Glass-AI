package com.voiceglass.app.core.insertion

import android.accessibilityservice.AccessibilityService
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Inserts finalized transcript text into the currently focused field of any app.
 * - Rejects password fields unconditionally.
 * - API 33+: Uses AccessibilityService.InputMethod.AccessibilityInputConnection.commitText
 *   so Gboard remains active and cursor/selection stay intact.
 * - API 29-32 (or fallback): Uses ACTION_SET_TEXT merged at cursor, with temporary
 *   clipboard paste fallback for WebViews/custom editors.
 */
class AccessibilityTextInserter(
    private val service: AccessibilityService
) {
    sealed interface InsertionResult {
        data object Success : InsertionResult
        data object BlockedPasswordField : InsertionResult
        data object NoFocusedEditableField : InsertionResult
        data object Failed : InsertionResult
    }

    private val mainHandler = Handler(Looper.getMainLooper())

    fun insertText(rawText: String): InsertionResult {
        val text = rawText.trim()
        if (text.isEmpty()) return InsertionResult.Success

        val focusedNode = findFocusedInputNode()
        if (PasswordFieldDetector.isPasswordNode(focusedNode)) {
            return InsertionResult.BlockedPasswordField
        }

        // Strategy 1: API 33+ Accessibility InputMethod commitText
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val inputMethod = service.inputMethod
            val conn = inputMethod?.currentInputConnection
            if (conn != null) {
                val formatted = buildApi33Insertion(focusedNode, text)
                val committed = runCatching {
                    conn.commitText(formatted, 1, null)
                    true
                }.getOrDefault(false)
                if (committed) {
                    return InsertionResult.Success
                }
            }
        }

        if (focusedNode == null || !focusedNode.isEditable) {
            return InsertionResult.NoFocusedEditableField
        }

        // Strategy 2: API 29-32 ACTION_SET_TEXT merged at cursor
        val isHint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusedNode.isShowingHintText
        } else {
            false
        }
        val existing = focusedNode.text?.toString().orEmpty()
        val merge = TextMergeStrategy.mergeAtCursor(
            existingText = existing,
            isShowingHint = isHint,
            selectionStart = focusedNode.textSelectionStart,
            selectionEnd = focusedNode.textSelectionEnd,
            incomingText = text
        )

        val setTextArgs = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, merge.mergedText)
        }
        if (focusedNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, setTextArgs)) {
            val selArgs = Bundle().apply {
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, merge.newCursorPosition)
                putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, merge.newCursorPosition)
            }
            focusedNode.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, selArgs)
            return InsertionResult.Success
        }

        // Strategy 3: Clipboard paste fallback (for Chrome/rich editors where ACTION_SET_TEXT fails)
        if (pasteWithClipboardRestore(focusedNode, merge.insertedTextFormatted)) {
            return InsertionResult.Success
        }

        return InsertionResult.Failed
    }

    private fun buildApi33Insertion(node: AccessibilityNodeInfo?, text: String): String {
        if (node == null) return "$text "
        val isHint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) node.isShowingHintText else false
        if (isHint) return text
        val existing = node.text?.toString().orEmpty()
        val selStart = node.textSelectionStart
        val idx = if (selStart in 0..existing.length) selStart else existing.length
        val charBefore = if (idx > 0) existing[idx - 1] else null
        return TextMergeStrategy.formatInsertionPrefix(charBefore, text)
    }

    private fun findFocusedInputNode(): AccessibilityNodeInfo? {
        service.rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.let {
            return it
        }
        val windows = runCatching { service.windows }.getOrNull().orEmpty()
        for (window in windows) {
            val root = runCatching { window.root }.getOrNull() ?: continue
            val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            if (focused != null) return focused
        }
        return null
    }

    private fun pasteWithClipboardRestore(node: AccessibilityNodeInfo, formattedText: String): Boolean {
        val clipboard = service.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
        val previousClip: ClipData? = runCatching { clipboard.primaryClip }.getOrNull()

        return try {
            clipboard.setPrimaryClip(ClipData.newPlainText("VoiceGlass", formattedText))
            val pasted = node.performAction(AccessibilityNodeInfo.ACTION_PASTE)
            mainHandler.postDelayed({
                runCatching {
                    if (previousClip != null) {
                        clipboard.setPrimaryClip(previousClip)
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        clipboard.clearPrimaryClip()
                    }
                }
            }, 350L)
            pasted
        } catch (_: Throwable) {
            false
        }
    }
}
