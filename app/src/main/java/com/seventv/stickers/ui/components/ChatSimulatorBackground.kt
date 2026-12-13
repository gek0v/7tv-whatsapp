package com.seventv.stickers.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.seventv.stickers.R
import com.seventv.stickers.ui.theme.CheckerboardDark
import com.seventv.stickers.ui.theme.CheckerboardLight
import com.seventv.stickers.ui.theme.WhatsAppDarkBubble
import com.seventv.stickers.ui.theme.WhatsAppDarkChatBackground
import com.seventv.stickers.ui.theme.WhatsAppLightBubble
import com.seventv.stickers.ui.theme.WhatsAppLightChatBackground

enum class ChatSimulatorMode {
    WHATSAPP_DARK,
    WHATSAPP_LIGHT,
    CHECKERBOARD
}

object ChatSimulatorDefaults {
    val DarkChat: Color = WhatsAppDarkChatBackground
    val DarkBubble: Color = WhatsAppDarkBubble
    val LightChat: Color = WhatsAppLightChatBackground
    val LightBubble: Color = WhatsAppLightBubble
    val CheckerDark: Color = CheckerboardDark
    val CheckerLight: Color = CheckerboardLight

    fun backgroundColor(mode: ChatSimulatorMode): Color = when (mode) {
        ChatSimulatorMode.WHATSAPP_DARK -> DarkChat
        ChatSimulatorMode.WHATSAPP_LIGHT -> LightChat
        ChatSimulatorMode.CHECKERBOARD -> CheckerLight
    }

    fun bubbleColor(mode: ChatSimulatorMode): Color = when (mode) {
        ChatSimulatorMode.WHATSAPP_DARK -> DarkBubble
        ChatSimulatorMode.WHATSAPP_LIGHT -> LightBubble
        ChatSimulatorMode.CHECKERBOARD -> Color.Transparent
    }

    fun modeTitle(mode: ChatSimulatorMode): String = when (mode) {
        ChatSimulatorMode.WHATSAPP_DARK -> "WA Dark"
        ChatSimulatorMode.WHATSAPP_LIGHT -> "WA Light"
        ChatSimulatorMode.CHECKERBOARD -> "Grid"
    }

    fun modeTitleRes(mode: ChatSimulatorMode): Int = when (mode) {
        ChatSimulatorMode.WHATSAPP_DARK -> R.string.chat_mode_wa_dark
        ChatSimulatorMode.WHATSAPP_LIGHT -> R.string.chat_mode_wa_light
        ChatSimulatorMode.CHECKERBOARD -> R.string.chat_mode_checkerboard
    }
}

@Composable
fun ChatSimulatorBackground(
    mode: ChatSimulatorMode,
    modifier: Modifier = Modifier,
    checkerSquareSize: Dp = 16.dp,
    content: @Composable BoxScope.() -> Unit
) {
    when (mode) {
        ChatSimulatorMode.WHATSAPP_DARK -> {
            Box(
                modifier = modifier.background(WhatsAppDarkChatBackground),
                content = content
            )
        }
        ChatSimulatorMode.WHATSAPP_LIGHT -> {
            Box(
                modifier = modifier.background(WhatsAppLightChatBackground),
                content = content
            )
        }
        ChatSimulatorMode.CHECKERBOARD -> {
            Box(modifier = modifier) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    val squarePx = checkerSquareSize.toPx()
                    if (squarePx > 0) {
                        val numCols = (size.width / squarePx).toInt() + 1
                        val numRows = (size.height / squarePx).toInt() + 1

                        // Draw base with CheckerboardLight
                        drawRect(CheckerboardLight)

                        // Draw dark checker squares
                        for (row in 0 until numRows) {
                            for (col in 0 until numCols) {
                                if ((row + col) % 2 == 1) {
                                    drawRect(
                                        color = CheckerboardDark,
                                        topLeft = Offset(col * squarePx, row * squarePx),
                                        size = Size(squarePx, squarePx)
                                    )
                                }
                            }
                        }
                    }
                }
                content()
            }
        }
    }
}
