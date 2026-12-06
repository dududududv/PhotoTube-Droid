package com.yunai.phototube.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.yunai.phototube.ui.theme.AppTheme
import com.yunai.phototube.ui.theme.LocalDarkTheme

/** Sleek Findroid-style crystal text field colors adapting cleanly to OLED dark and Apple light. */
@Composable
internal fun glassTextFieldColors(): TextFieldColors {
    val colors = AppTheme.colors
    val dark = LocalDarkTheme.current
    return OutlinedTextFieldDefaults.colors(
        focusedContainerColor = if (dark) Color.White.copy(alpha = 0.075f) else Color.Black.copy(alpha = 0.04f),
        unfocusedContainerColor = if (dark) Color.White.copy(alpha = 0.055f) else Color.Black.copy(alpha = 0.03f),
        disabledContainerColor = if (dark) Color.White.copy(alpha = 0.03f) else Color.Black.copy(alpha = 0.02f),
        errorContainerColor = colors.destructive.copy(alpha = 0.08f),
        focusedBorderColor = colors.accent.copy(alpha = 0.80f),
        unfocusedBorderColor = if (dark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.10f),
        disabledBorderColor = if (dark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.05f),
        errorBorderColor = colors.destructive.copy(alpha = 0.78f),
        focusedTextColor = colors.text,
        unfocusedTextColor = colors.text,
        disabledTextColor = colors.tertiary,
        errorTextColor = colors.text,
        cursorColor = colors.accent,
        focusedLabelColor = colors.accent,
        unfocusedLabelColor = colors.tertiary,
        focusedPlaceholderColor = colors.tertiary,
        unfocusedPlaceholderColor = colors.tertiary,
        focusedLeadingIconColor = colors.secondary,
        unfocusedLeadingIconColor = colors.tertiary,
        focusedTrailingIconColor = colors.secondary,
        unfocusedTrailingIconColor = colors.tertiary,
        focusedSupportingTextColor = colors.secondary,
        unfocusedSupportingTextColor = colors.secondary,
        errorSupportingTextColor = colors.destructive,
    )
}

@Composable
internal fun GlassTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = Int.MAX_VALUE,
    isError: Boolean = false,
    supportingText: (@Composable () -> Unit)? = null,
    placeholder: String? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        isError = isError,
        supportingText = supportingText,
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        label = if (label.isNotEmpty()) ({ Text(label) }) else null,
        placeholder = placeholder?.let { p -> { Text(p) } },
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        shape = RoundedCornerShape(14.dp),
        colors = glassTextFieldColors(),
    )
}
