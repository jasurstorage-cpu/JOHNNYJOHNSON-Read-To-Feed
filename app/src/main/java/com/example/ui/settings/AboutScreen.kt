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
import com.example.data.local.AppLanguage
import com.example.ui.theme.FestivePineSprig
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
                    style = if (LocalAppLanguage.current == AppLanguage.RUSSIAN) {
                        ReedTheme.typography.headlineLarge
                    } else {
                        ReedTheme.typography.headlineLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 32.sp,
                            letterSpacing = (-0.8).sp
                        )
                    },
                    color = ReedTheme.colors.textPrimary,
                    modifier = Modifier
                        .padding(horizontal = 24.dp, vertical = 4.dp)
                        .testTag("about_screen_title")
                )

                Spacer(modifier = Modifier.height(12.dp))
                ReedDivider(color = ReedTheme.colors.borderStrong)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    ReedSurface(
                        shape = RoundedCornerShape(20.dp),
                        color = ReedTheme.colors.surface,
                        border = BorderStroke(1.dp, ReedTheme.colors.borderStrong),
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
                        shape = RoundedCornerShape(20.dp),
                        color = ReedTheme.colors.surface,
                        border = BorderStroke(1.dp, ReedTheme.colors.borderStrong),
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
                        shape = RoundedCornerShape(20.dp),
                        color = ReedTheme.colors.surface,
                        border = BorderStroke(1.dp, ReedTheme.colors.borderStrong),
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
                }
            }
        }
    }
}
