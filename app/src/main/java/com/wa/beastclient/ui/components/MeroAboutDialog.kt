package com.wa.beastclient.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wa.beastclient.BuildConfig
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppRadius
import com.wa.beastclient.ui.theme.WuppTextSize

/**
 * About Mero Chat: who made it, how to reach them, what it is not, and what it is built on.
 */
@Composable
fun MeroAboutDialog(onDismiss: () -> Unit) {
    val colors = LocalWaColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.elevatedBar,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        shape = RoundedCornerShape(WuppRadius.XXLarge),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(colors.brightGreen.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = colors.brightGreen,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Mero Chat",
                        fontSize = WuppTextSize.TitleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Version ${BuildConfig.VERSION_NAME}",
                        fontSize = WuppTextSize.BodySmall,
                        color = colors.textSecondary
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Developed by Amr Hassan",
                    fontSize = WuppTextSize.Body,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                Text(
                    text = "amrhassan23@yahoo.com\n@AmrHassanESL",
                    fontSize = WuppTextSize.Body,
                    lineHeight = 20.sp,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Mero Chat is an unofficial client. It is not affiliated with, endorsed by, " +
                        "or connected to WhatsApp LLC or Meta Platforms, Inc.",
                    fontSize = WuppTextSize.Body,
                    lineHeight = 20.sp,
                    color = colors.textSecondary
                )
                Text(
                    text = "Linking a number to an unofficial client can get that number banned. " +
                        "Use it on a number you can afford to lose, never on your main one.",
                    fontSize = WuppTextSize.Body,
                    lineHeight = 20.sp,
                    color = colors.textSecondary
                )
                Text(
                    text = "Built on Wupp (GPL-3.0-or-later) and whatsapp-rust (MIT). " +
                        "This app is free software under the GNU General Public License v3.0 or later, " +
                        "and its source is published.",
                    fontSize = WuppTextSize.BodySmall,
                    lineHeight = 18.sp,
                    color = colors.textSecondary
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = colors.brightGreen, fontWeight = FontWeight.SemiBold)
            }
        },
        modifier = Modifier.fillMaxWidth()
    )
}
