package com.voiceglass.app.core.insertion

import android.text.InputType
import android.view.accessibility.AccessibilityNodeInfo

object PasswordFieldDetector {

    fun isPasswordNode(node: AccessibilityNodeInfo?): Boolean {
        if (node == null) return false
        return isPasswordInput(
            isPasswordFlag = node.isPassword,
            inputType = node.inputType
        )
    }

    fun isPasswordInput(isPasswordFlag: Boolean, inputType: Int): Boolean {
        if (isPasswordFlag) return true
        val klass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        return when (klass) {
            InputType.TYPE_CLASS_TEXT -> variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            InputType.TYPE_CLASS_NUMBER -> variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
            else -> false
        }
    }
}
