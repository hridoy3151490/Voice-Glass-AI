package com.voiceglass.app.core.insertion

import android.text.InputType
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PasswordFieldDetectorTest {

    @Test
    fun detectsAllPasswordVariationsAndIsPasswordFlag() {
        assertTrue(PasswordFieldDetector.isPasswordInput(isPasswordFlag = true, inputType = 0))
        assertTrue(
            PasswordFieldDetector.isPasswordInput(
                isPasswordFlag = false,
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            )
        )
        assertTrue(
            PasswordFieldDetector.isPasswordInput(
                isPasswordFlag = false,
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
            )
        )
        assertTrue(
            PasswordFieldDetector.isPasswordInput(
                isPasswordFlag = false,
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            )
        )
        assertTrue(
            PasswordFieldDetector.isPasswordInput(
                isPasswordFlag = false,
                inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            )
        )
        assertFalse(
            PasswordFieldDetector.isPasswordInput(
                isPasswordFlag = false,
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            )
        )
    }
}
