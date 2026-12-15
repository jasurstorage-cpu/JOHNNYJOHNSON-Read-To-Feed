package com.example.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.ui.common.ChangelogBulletList
import com.example.ui.common.ChangelogData
import com.example.ui.theme.FestivePineSprig
import com.example.ui.theme.FestiveTopGarland
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.ReedDivider
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIconButton
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme
import com.example.ui.theme.WarmCharcoalBottomSnowdrift

@Composable
fun AboutScreen(
    onBackClick: () -> Unit
) {
    BackHandler {
        onBackClick()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ReedTheme.colors.background)
    ) {
        WarmCharcoalBottomSnowdrift(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .fillMaxWidth()
                .height(110.dp)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            FestiveTopGarland()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ReedIconButton(
                    onClick = onBackClick,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("about_back_btn")
                ) {
                    ReedIcon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.common_back),
                        tint = ReedTheme.colors.textPrimary
                    )
                }

                FestivePineSprig(
                    mirrored = true,
                    color = ReedTheme.colors.textPrimary,
                    modifier = Modifier
                        .padding(end = 12.dp)
                        .size(20.dp)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
            ) {
                ReedText(
                    text = stringResource(R.string.about_title),
                    style = ReedTheme.typography.headlineLarge.copy(
                        fontSize = 32.sp,
                        letterSpacing = (-0.8).sp
                    ),
                    color = ReedTheme.colors.textPrimary,
                    modifier = Modifier
                        .padding(horizontal = 24.dp, vertical = 4.dp)
                        .testTag("about_screen_title")
                )

                Spacer(modifier = Modifier.height(12.dp))
                ReedDivider(color = ReedTheme.colors.cardBorder)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    ReedSurface(
                        shape = RoundedCornerShape(16.dp),
                        color = ReedTheme.colors.surface,
                        border = BorderStroke(1.dp, ReedTheme.colors.cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("about_identity_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_reed_rabbit),
                                    contentDescription = stringResource(R.string.home_brand_title),
                                    colorFilter = ColorFilter.tint(ReedTheme.colors.textPrimary),
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.size(width = 32.dp, height = 24.dp)
                                )
                                Column {
                                    ReedText(
                                        text = stringResource(R.string.home_brand_title),
                                        style = ReedTheme.typography.titleLarge.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = ReedTheme.colors.textPrimary
                                    )
                                    ReedText(
                                        text = stringResource(R.string.about_version_label, BuildConfig.VERSION_NAME),
                                        style = ReedTheme.typography.labelMedium,
                                        color = ReedTheme.colors.textSecondary,
                                        modifier = Modifier.testTag("about_version_text")
                                    )
                                }
                            }

                            ReedDivider(color = ReedTheme.colors.borderSubtle)

                            ReedText(
                                text = stringResource(R.string.about_mission_body),
                                style = ReedTheme.typography.bodyMedium,
                                color = ReedTheme.colors.textPrimary
                            )
                        }
                    }

                    ReedSurface(
                        shape = RoundedCornerShape(16.dp),
                        color = ReedTheme.colors.surface,
                        border = BorderStroke(1.dp, ReedTheme.colors.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ReedText(
                                text = stringResource(R.string.about_study_system_title),
                                style = ReedTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = ReedTheme.colors.textPrimary
                            )
                            ReedText(
                                text = stringResource(R.string.about_study_system_body),
                                style = ReedTheme.typography.bodySmall,
                                color = ReedTheme.colors.textSecondary
                            )
                        }
                    }

                    ReedSurface(
                        shape = RoundedCornerShape(16.dp),
                        color = ReedTheme.colors.surface,
                        border = BorderStroke(1.dp, ReedTheme.colors.cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ReedText(
                                text = stringResource(R.string.about_privacy_title),
                                style = ReedTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = ReedTheme.colors.textPrimary
                            )
                            ReedText(
                                text = stringResource(R.string.about_privacy_body),
                                style = ReedTheme.typography.bodySmall,
                                color = ReedTheme.colors.textSecondary
                            )
                        }
                    }

                    ChangelogCard()
                }
            }
        }
    }
}

@Composable
private fun ChangelogCard() {
    val language = LocalAppLanguage.current
    val entries = ChangelogData.entries
    val isCollapsible = entries.size > 1
    var expandedVersions by remember {
        mutableStateOf(entries.firstOrNull()?.versionName?.let { setOf(it) }.orEmpty())
    }

    ReedSurface(
        shape = RoundedCornerShape(16.dp),
        color = ReedTheme.colors.surface,
        border = BorderStroke(1.dp, ReedTheme.colors.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("about_changelog_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ReedText(
                text = stringResource(R.string.about_changelog_title),
                style = ReedTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.4.sp
                ),
                color = ReedTheme.colors.textSecondary,
                modifier = Modifier.testTag("about_changelog_title")
            )

            ReedDivider(color = ReedTheme.colors.borderSubtle)

            entries.forEachIndexed { index, entry ->
                val isExpanded = !isCollapsible || entry.versionName in expandedVersions
                val rowModifier = if (isCollapsible) {
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable {
                            expandedVersions = if (entry.versionName in expandedVersions) {
                                expandedVersions - entry.versionName
                            } else {
                                expandedVersions + entry.versionName
                            }
                        }
                } else {
                    Modifier.fillMaxWidth()
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = rowModifier.testTag("changelog_version_${entry.versionName}"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ReedText(
                            text = stringResource(R.string.about_changelog_version_header, entry.versionName),
                            style = ReedTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = ReedTheme.colors.textPrimary
                        )
                        if (isCollapsible) {
                            ReedText(
                                text = if (isExpanded) "▴" else "▾",
                                style = ReedTheme.typography.labelLarge,
                                color = ReedTheme.colors.textSecondary
                            )
                        }
                    }

                    if (isExpanded) {
                        ChangelogBulletList(
                            bullets = entry.bulletsFor(language),
                            textColor = ReedTheme.colors.textSecondary
                        )
                    }
                }

                if (index < entries.lastIndex) {
                    ReedDivider(color = ReedTheme.colors.borderSubtle)
                }
            }
        }
    }
}
