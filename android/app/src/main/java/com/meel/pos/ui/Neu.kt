package com.meel.pos.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.min
import android.graphics.Paint as NativePaint

/**
 * Neumorphic surface: the element looks raised (soft light and dark shadows),
 * or pressed in when [pressed] is true (flat fill, no outer shadow).
 */
fun Modifier.neu(
    radius: Dp = 18.dp,
    depth: Dp = 6.dp,
    pressed: Boolean = false,
    fill: Color = Iv,
): Modifier = drawBehind {
    val w = size.width
    val h = size.height
    val r = min(radius.toPx(), min(w, h) / 2f)
    val d = depth.toPx()
    drawIntoCanvas { canvas ->
        val native = canvas.nativeCanvas
        val paint = NativePaint().apply {
            isAntiAlias = true
            color = fill.toArgb()
        }
        if (!pressed) {
            paint.setShadowLayer(d * 1.8f, d * 0.7f, d * 0.7f, ShadowDark.toArgb())
            native.drawRoundRect(0f, 0f, w, h, r, r, paint)
            paint.setShadowLayer(d * 1.8f, -d * 0.7f, -d * 0.7f, ShadowLight.toArgb())
            native.drawRoundRect(0f, 0f, w, h, r, r, paint)
        }
        paint.clearShadowLayer()
        native.drawRoundRect(0f, 0f, w, h, r, r, paint)
    }
}

/** Faint mashrabiya-style lattice behind the screens. */
fun Modifier.latticeBackground(): Modifier = drawBehind {
    val step = 40.dp.toPx()
    val line = Gold.copy(alpha = 0.08f)
    var x = 0f
    while (x <= size.width) {
        drawLine(line, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
        x += step
    }
    var y = 0f
    while (y <= size.height) {
        drawLine(line, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        y += step
    }
}

@Composable
fun NeuButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primary: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val shape = RoundedCornerShape(16.dp)
    val fill = when {
        !enabled -> Iv2
        primary -> Gold2
        else -> Iv
    }
    Box(
        modifier
            .neu(radius = 16.dp, depth = 5.dp, pressed = pressed || !enabled, fill = fill)
            .clip(shape)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (enabled) Wood else Mute,
            fontFamily = ElMessiri,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
        )
    }
}

@Composable
fun NeuChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier
            .neu(radius = 50.dp, depth = 4.dp, pressed = selected, fill = if (selected) Gold2 else Iv)
            .clip(RoundedCornerShape(50))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (selected) Wood else Ink,
            fontFamily = Tajawal,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
        )
    }
}

/** Text input that looks pressed into the surface. */
@Composable
fun NeuField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    keyboard: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    minLines: Int = 1,
    visual: VisualTransformation = VisualTransformation.None,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, color = Mute, fontSize = 13.sp, modifier = Modifier.padding(start = 6.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .neu(radius = 14.dp, depth = 4.dp, pressed = true, fill = Iv2)
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = singleLine,
                minLines = minLines,
                keyboardOptions = KeyboardOptions(keyboardType = keyboard),
                visualTransformation = visual,
                textStyle = TextStyle(color = Ink, fontSize = 16.sp, fontFamily = Tajawal),
                cursorBrush = SolidColor(Gold),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Arch-topped frame for product photos, like the mashrabiya arches of the menu. */
val ArchShape = RoundedCornerShape(topStart = 70.dp, topEnd = 70.dp, bottomStart = 14.dp, bottomEnd = 14.dp)
