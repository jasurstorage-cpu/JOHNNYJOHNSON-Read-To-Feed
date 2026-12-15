package com.example.ui.create

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Info
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.AppLanguage
import com.example.domain.model.TopikLevel
import com.example.domain.model.TopikQuestionType
import com.example.ui.theme.FestiveTopGarland
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.ReedButton
import com.example.ui.theme.ReedCircularProgressIndicator
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIconButton
import com.example.ui.theme.ReedIcons
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTextField
import com.example.ui.theme.ReedTheme

private object CreateEditorialColors {
    val Background: Color @Composable get() = ReedTheme.colors.background
    val CardWhite: Color @Composable get() = ReedTheme.colors.surface
    val CharcoalBlack: Color @Composable get() = ReedTheme.colors.accentDark
    val PureWhite: Color @Composable get() = ReedTheme.colors.onAccentDark
    val MutedGray: Color @Composable get() = ReedTheme.colors.textSecondary
    val GraphiteBorder: Color @Composable get() = ReedTheme.colors.cardBorder
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateReadingScreen(
    viewModel: CreateReadingViewModel,
    onBackClick: () -> Unit,
    onGeneratedSuccess: (String) -> Unit,
    onNavigateToSettings: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var isFormatsExpanded by remember { mutableStateOf(false) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (isFormatsExpanded) 180f else 0f,
        label = "accordion_chevron_rotation"
    )

    BackHandler {
        if (uiState.isGenerating) {
            viewModel.cancelGeneration()
        }
        onBackClick()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CreateEditorialColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        FestiveTopGarland(subtle = true)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 12.dp)
        ) {
            // Top Bar with minimalist back button
        ReedIconButton(
            onClick = {
                if (uiState.isGenerating) {
                    viewModel.cancelGeneration()
                }
                onBackClick()
            },
            modifier = Modifier
                .size(48.dp)
                .testTag("create_back_button")
        ) {
            ReedIcon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.common_back),
                tint = CreateEditorialColors.CharcoalBlack
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Editorial Title
        ReedText(
            text = stringResource(R.string.create_title),
            style = if (LocalAppLanguage.current == AppLanguage.RUSSIAN) {
                ReedTheme.typography.headlineLarge
            } else {
                ReedTheme.typography.headlineLarge.copy(
                    fontSize = 32.sp,
                    letterSpacing = (-0.8).sp
                )
            },
            color = CreateEditorialColors.CharcoalBlack,
            modifier = Modifier.testTag("create_screen_title")
        )

        if (uiState.hasApiKey == false) {
            Spacer(modifier = Modifier.height(20.dp))
            ReedSurface(
                shape = RoundedCornerShape(16.dp),
                color = CreateEditorialColors.CardWhite,
                border = BorderStroke(1.dp, CreateEditorialColors.GraphiteBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("create_missing_api_key_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp)
                ) {
                    ReedText(
                        text = stringResource(R.string.create_missing_key_title),
                        style = ReedTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = CreateEditorialColors.CharcoalBlack
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    ReedText(
                        text = stringResource(R.string.create_missing_key_message),
                        style = ReedTheme.typography.bodyMedium.copy(
                            lineHeight = 22.sp
                        ),
                        color = CreateEditorialColors.MutedGray
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    ReedButton(
                        onClick = onNavigateToSettings,
                        shape = CircleShape,
                        containerColor = CreateEditorialColors.CharcoalBlack,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("go_to_settings_button")
                    ) {
                        ReedText(
                            text = stringResource(R.string.create_open_settings),
                            style = ReedTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = CreateEditorialColors.PureWhite
                        )
                    }
                }
            }
            return@Column
        }

        Spacer(modifier = Modifier.height(6.dp))

        ReedText(
            text = stringResource(R.string.create_subtitle),
            style = ReedTheme.typography.bodyMedium,
            color = CreateEditorialColors.MutedGray
        )

        Spacer(modifier = Modifier.height(24.dp))

        // Large Topic Input Field
        ReedTextField(
            value = uiState.topic,
            onValueChange = viewModel::onTopicChange,
            enabled = !uiState.isGenerating,
            placeholder = {
                ReedText(
                    text = stringResource(R.string.create_topic_placeholder),
                    style = ReedTheme.typography.bodyLarge,
                    color = CreateEditorialColors.MutedGray
                )
            },
            minLines = 3,
            maxLines = 5,
            shape = RoundedCornerShape(24.dp),
            containerColor = CreateEditorialColors.CardWhite,
            focusedBorderColor = CreateEditorialColors.CharcoalBlack,
            unfocusedBorderColor = CreateEditorialColors.CharcoalBlack.copy(alpha = 0.45f),
            textColor = CreateEditorialColors.CharcoalBlack,
            cursorColor = CreateEditorialColors.CharcoalBlack,
            textStyle = ReedTheme.typography.bodyLarge,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("topic_input_field")
        )

        Spacer(modifier = Modifier.height(24.dp))

        // TOPIK Level Selector
        ReedText(
            text = stringResource(R.string.create_level_label),
            style = ReedTheme.typography.labelMedium.copy(
                letterSpacing = 1.4.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = CreateEditorialColors.MutedGray
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TopikLevel.entries.forEach { level ->
                val isSelected = uiState.selectedLevel == level
                ReedSurface(
                    onClick = { if (!uiState.isGenerating) viewModel.onLevelSelected(level) },
                    shape = CircleShape,
                    color = if (isSelected) CreateEditorialColors.CharcoalBlack else CreateEditorialColors.CardWhite,
                    border = if (isSelected) null else BorderStroke(1.dp, CreateEditorialColors.GraphiteBorder),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("level_chip_${level.name}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ReedText(
                            text = level.displayName,
                            style = ReedTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = if (isSelected) CreateEditorialColors.PureWhite else CreateEditorialColors.CharcoalBlack
                        )
                    }
                }
            }
        }

        uiState.error?.let { error ->
            val errorText = when (error) {
                is CreateReadingError.MissingApiKey -> stringResource(R.string.create_error_missing_api_key)
                is CreateReadingError.Timeout -> stringResource(R.string.create_error_timeout)
                is CreateReadingError.OfflineOrNetwork -> stringResource(R.string.create_error_network)
                is CreateReadingError.HttpFailure -> when (error.statusCode) {
                    401, 403 -> stringResource(R.string.create_error_invalid_key, error.statusCode)
                    429 -> stringResource(R.string.create_error_rate_limit)
                    in 500..599 -> stringResource(R.string.create_error_server, error.statusCode)
                    else -> stringResource(R.string.create_error_http, error.statusCode)
                }
                is CreateReadingError.GenerationFailed -> error.detail?.takeIf { it.isNotBlank() }
                    ?: stringResource(R.string.create_error_failed)
            }
            Spacer(modifier = Modifier.height(14.dp))
            ReedSurface(
                shape = RoundedCornerShape(12.dp),
                color = CreateEditorialColors.CardWhite,
                border = BorderStroke(1.dp, CreateEditorialColors.CharcoalBlack),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    ReedText(
                        text = errorText,
                        style = ReedTheme.typography.bodySmall,
                        color = CreateEditorialColors.CharcoalBlack
                    )
                    if (uiState.isMissingApiKey) {
                        Spacer(modifier = Modifier.height(10.dp))
                        ReedButton(
                            onClick = onNavigateToSettings,
                            shape = CircleShape,
                            containerColor = Color.Transparent,
                            border = BorderStroke(1.dp, CreateEditorialColors.CharcoalBlack),
                            modifier = Modifier.testTag("go_to_settings_button")
                        ) {
                            ReedText(
                                text = stringResource(R.string.create_open_settings),
                                style = ReedTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = CreateEditorialColors.CharcoalBlack
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(28.dp))

        // Primary CTA Button
        ReedButton(
            onClick = { viewModel.generateReading(onGeneratedSuccess) },
            enabled = !uiState.isGenerating,
            shape = CircleShape,
            containerColor = CreateEditorialColors.CharcoalBlack,
            disabledContainerColor = CreateEditorialColors.CharcoalBlack.copy(alpha = 0.6f),
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .testTag("generate_reading_cta")
        ) {
            if (uiState.isGenerating) {
                ReedCircularProgressIndicator(
                    color = CreateEditorialColors.PureWhite,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                ReedText(
                    text = stringResource(R.string.create_generating),
                    style = ReedTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = CreateEditorialColors.PureWhite
                )
            } else {
                ReedIcon(
                    imageVector = ReedIcons.AutoAwesome,
                    contentDescription = null,
                    tint = CreateEditorialColors.PureWhite,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                ReedText(
                    text = stringResource(R.string.create_generate_cta),
                    style = ReedTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = CreateEditorialColors.PureWhite
                )
            }
        }

        if (uiState.isGenerating) {
            Spacer(modifier = Modifier.height(12.dp))
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ReedText(
                    text = stringResource(R.string.create_generating_helper_note),
                    style = ReedTheme.typography.bodySmall,
                    color = CreateEditorialColors.MutedGray,
                    modifier = Modifier.testTag("create_generating_helper_note")
                )
                Spacer(modifier = Modifier.height(8.dp))
                ReedButton(
                    onClick = viewModel::cancelGeneration,
                    shape = CircleShape,
                    containerColor = Color.Transparent,
                    border = BorderStroke(1.dp, CreateEditorialColors.GraphiteBorder),
                    modifier = Modifier.testTag("create_cancel_generation_btn")
                ) {
                    ReedText(
                        text = stringResource(R.string.common_cancel),
                        style = ReedTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = CreateEditorialColors.CharcoalBlack
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Collapsible Accordion Hint for 10 Official TOPIK Formats
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable { isFormatsExpanded = !isFormatsExpanded }
                .padding(horizontal = 8.dp, vertical = 12.dp)
                .testTag("topik_formats_accordion_toggle"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            ReedIcon(
                imageVector = Icons.Outlined.Info,
                contentDescription = null,
                tint = CreateEditorialColors.MutedGray,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            ReedText(
                text = stringResource(R.string.create_formats_hint),
                style = ReedTheme.typography.bodySmall.copy(
                    fontWeight = FontWeight.Medium
                ),
                color = CreateEditorialColors.MutedGray
            )
            Spacer(modifier = Modifier.width(4.dp))
            ReedIcon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = if (isFormatsExpanded) {
                    stringResource(R.string.create_formats_collapse)
                } else {
                    stringResource(R.string.create_formats_expand)
                },
                tint = CreateEditorialColors.MutedGray,
                modifier = Modifier
                    .size(18.dp)
                    .rotate(chevronRotation)
            )
        }

        AnimatedVisibility(
            visible = isFormatsExpanded,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            ReedSurface(
                shape = RoundedCornerShape(24.dp),
                color = CreateEditorialColors.CardWhite,
                border = BorderStroke(1.dp, CreateEditorialColors.GraphiteBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .testTag("topik_formats_accordion_content")
            ) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TopikQuestionType.entries.forEachIndexed { index, type ->
                        ReedSurface(
                            shape = RoundedCornerShape(50),
                            color = CreateEditorialColors.Background,
                            border = BorderStroke(1.dp, CreateEditorialColors.GraphiteBorder)
                        ) {
                            ReedText(
                                text = "${index + 1}. ${type.categoryNameKo}",
                                style = ReedTheme.typography.labelSmall,
                                color = CreateEditorialColors.CharcoalBlack,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }
        }
    }
}
