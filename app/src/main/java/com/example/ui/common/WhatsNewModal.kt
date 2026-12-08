package com.example.ui.common

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.ReedDivider
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme

@Composable
fun WhatsNewModalOverlay(
    onDismiss: () -> Unit,
    versionName: String = BuildConfig.VERSION_NAME
) {
    val language = LocalAppLanguage.current
    val entry = remember(versionName) { ChangelogData.entryForVersion(versionName) }
    val bullets = remember(entry, language) { entry.bulletsFor(language) }

    BackHandler(onBack = onDismiss)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.42f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 24.dp)
            .testTag("whats_new_backdrop"),
        contentAlignment = Alignment.Center
    ) {
        ReedSurface(
            shape = RoundedCornerShape(16.dp),
            color = ReedTheme.colors.surface,
            border = BorderStroke(1.dp, ReedTheme.colors.cardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .testTag("whats_new_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp)
            ) {
                ReedText(
                    text = stringResource(R.string.whats_new_header, entry.versionName),
                    style = ReedTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.4.sp
                    ),
                    color = ReedTheme.colors.textSecondary,
                    modifier = Modifier.testTag("whats_new_title")
                )

                Spacer(modifier = Modifier.height(14.dp))
                ReedDivider(color = ReedTheme.colors.borderSubtle)
                Spacer(modifier = Modifier.height(16.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ChangelogBulletList(
                        bullets = bullets,
                        textColor = ReedTheme.colors.textPrimary
                    )
                }

                Spacer(modifier = Modifier.height(22.dp))

                ReedSurface(
                    onClick = onDismiss,
                    shape = CircleShape,
                    color = ReedTheme.colors.accentDark,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("whats_new_got_it_btn")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        ReedText(
                            text = stringResource(R.string.whats_new_got_it),
                            style = ReedTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = ReedTheme.colors.onAccentDark
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ChangelogBulletList(
    bullets: List<String>,
    textColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        bullets.forEach { bullet ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 7.dp)
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(ReedTheme.colors.textSecondary)
                )
                ReedText(
                    text = bullet,
                    style = ReedTheme.typography.bodySmall.copy(
                        lineHeight = 19.sp
                    ),
                    color = textColor,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
