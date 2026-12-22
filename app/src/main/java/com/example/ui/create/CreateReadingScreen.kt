package com.example.ui.create

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Info
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.AppLanguage
import com.example.domain.model.TopikLevel
import com.example.domain.model.TopikQuestionType
import com.example.ui.theme.EditorialEaseOut
import com.example.ui.theme.FestiveTopGarland
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalReducedMotion
import com.example.ui.theme.ReedButton
import com.example.ui.theme.ReedCircularProgressIndicator
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIconButton
import com.example.ui.theme.ReedIcons
import com.example.ui.theme.ReedMotionDuration
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTextField
import com.example.ui.theme.ReedTheme
import kotlinx.coroutines.launch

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
    val reducedMotion = LocalReducedMotion.current
    var isFormatsExpanded by rememberSaveable { mutableStateOf(false) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (isFormatsExpanded) 180f else 0f,
        animationSpec = tween(
            durationMillis = if (reducedMotion) 0 else ReedMotionDuration.TAB,
            easing = EditorialEaseOut
        ),
        label = "accordion_chevron_rotation"
    )

    BackHandler {
        if (uiState.isGenerating) {
            viewModel.cancelGeneration()
        } else {
            onBackClick()
        }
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
                    val chipBg by animateColorAsState(
                        targetValue = if (isSelected) CreateEditorialColors.CharcoalBlack else CreateEditorialColors.CardWhite,
                        animationSpec = tween(
                            durationMillis = if (reducedMotion) 0 else ReedMotionDuration.TAB,
                            easing = EditorialEaseOut
                        ),
                        label = "level_chip_bg_${level.name}"
                    )
                    val chipText by animateColorAsState(
                        targetValue = if (isSelected) CreateEditorialColors.PureWhite else CreateEditorialColors.CharcoalBlack,
                        animationSpec = tween(
                            durationMillis = if (reducedMotion) 0 else ReedMotionDuration.TAB,
                            easing = EditorialEaseOut
                        ),
                        label = "level_chip_fg_${level.name}"
                    )
                    ReedSurface(
                        onClick = { if (!uiState.isGenerating) viewModel.onLevelSelected(level) },
                        shape = CircleShape,
                        color = chipBg,
                        border = if (isSelected) null else BorderStroke(1.dp, CreateEditorialColors.GraphiteBorder),
                        pressScale = 0.95f,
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
                                color = chipText
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Offline Pack Selector (1 / 3 / 5)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ReedText(
                    text = stringResource(R.string.create_offline_pack_label),
                    style = ReedTheme.typography.labelMedium.copy(
                        letterSpacing = 1.4.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = CreateEditorialColors.MutedGray
                )
                ReedText(
                    text = stringResource(
                        R.string.create_offline_pack_slots,
                        uiState.offlineQueueCount,
                        uiState.maxQueueSize
                    ),
                    style = ReedTheme.typography.labelSmall.copy(
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.Medium
                    ),
                    color = CreateEditorialColors.MutedGray,
                    modifier = Modifier.testTag("offline_pack_slots_label")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CreateReadingUiState.ALLOWED_PACK_SIZES.forEach { size ->
                    val enabled = !uiState.isGenerating && uiState.isPackSizeEnabled(size)
                    val isSelected = !uiState.isQueueFull && uiState.selectedPackSize == size
                    val targetBg = when {
                        isSelected -> CreateEditorialColors.CharcoalBlack
                        else -> CreateEditorialColors.CardWhite
                    }
                    val targetFg = when {
                        isSelected -> CreateEditorialColors.PureWhite
                        enabled -> CreateEditorialColors.CharcoalBlack
                        else -> CreateEditorialColors.MutedGray.copy(alpha = 0.5f)
                    }
                    val chipBg by animateColorAsState(
                        targetValue = targetBg,
                        animationSpec = tween(
                            durationMillis = if (reducedMotion) 0 else ReedMotionDuration.TAB,
                            easing = EditorialEaseOut
                        ),
                        label = "pack_chip_bg_$size"
                    )
                    val chipFg by animateColorAsState(
                        targetValue = targetFg,
                        animationSpec = tween(
                            durationMillis = if (reducedMotion) 0 else ReedMotionDuration.TAB,
                            easing = EditorialEaseOut
                        ),
                        label = "pack_chip_fg_$size"
                    )
                    ReedSurface(
                        onClick = { viewModel.onPackSizeSelected(size) },
                        enabled = enabled,
                        shape = CircleShape,
                        color = chipBg,
                        border = if (isSelected) {
                            null
                        } else {
                            BorderStroke(
                                1.dp,
                                CreateEditorialColors.GraphiteBorder.copy(alpha = if (enabled) 1f else 0.45f)
                            )
                        },
                        pressScale = 0.95f,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("offline_pack_chip_$size")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ReedText(
                                text = size.toString(),
                                style = ReedTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = chipFg
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            ReedText(
                text = if (uiState.isQueueFull) {
                    stringResource(R.string.create_offline_pack_full)
                } else {
                    stringResource(R.string.create_offline_pack_hint)
                },
                style = ReedTheme.typography.bodySmall,
                color = CreateEditorialColors.MutedGray,
                modifier = Modifier.testTag("offline_pack_helper_text")
            )

            val nextQueued = uiState.nextQueuedReading
            if (uiState.offlineQueueCount > 0 && nextQueued != null) {
                Spacer(modifier = Modifier.height(10.dp))
                ReedSurface(
                    onClick = { onGeneratedSuccess(nextQueued.id) },
                    shape = RoundedCornerShape(12.dp),
                    color = CreateEditorialColors.CardWhite,
                    border = BorderStroke(1.dp, CreateEditorialColors.GraphiteBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_offline_queue_shortcut")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            ReedText(
                                text = pluralStringResource(
                                    R.plurals.home_offline_queue_title,
                                    uiState.offlineQueueCount,
                                    uiState.offlineQueueCount
                                ),
                                style = ReedTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = CreateEditorialColors.CharcoalBlack,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            ReedText(
                                text = nextQueued.title.ifBlank { nextQueued.topic },
                                style = ReedTheme.typography.bodySmall,
                                color = CreateEditorialColors.MutedGray,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        ReedIcon(
                            imageVector = ReedIcons.MenuBook,
                            contentDescription = stringResource(R.string.home_offline_queue_tap_hint),
                            tint = CreateEditorialColors.CharcoalBlack,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            uiState.batchSummary?.let { summary ->
                Spacer(modifier = Modifier.height(14.dp))
                BatchSummaryCard(
                    summary = summary,
                    onOpenNext = {
                        val targetId = summary.firstCreatedId ?: return@BatchSummaryCard
                        viewModel.dismissBatchSummary()
                        onGeneratedSuccess(targetId)
                    },
                    onDismiss = viewModel::dismissBatchSummary
                )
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

            Spacer(modifier = Modifier.height(26.dp))

            // Primary CTA Button
            val ctaEnabled = !uiState.isGenerating && !uiState.isQueueFull
            val effectivePackCount = uiState.selectedPackSize.coerceAtLeast(1)
            ReedButton(
                onClick = { viewModel.generateReading(onGeneratedSuccess) },
                enabled = ctaEnabled,
                shape = CircleShape,
                containerColor = CreateEditorialColors.CharcoalBlack,
                disabledContainerColor = CreateEditorialColors.CharcoalBlack.copy(alpha = 0.55f),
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
                    val progressLabel = if (uiState.batchTotalCount > 1) {
                        stringResource(
                            R.string.create_batch_preparing,
                            uiState.batchCurrentIndex.coerceAtLeast(1),
                            uiState.batchTotalCount
                        )
                    } else {
                        stringResource(R.string.create_generating)
                    }
                    ReedText(
                        text = progressLabel,
                        style = ReedTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = CreateEditorialColors.PureWhite,
                        modifier = Modifier.testTag("create_generating_progress_label")
                    )
                } else {
                    ReedIcon(
                        imageVector = ReedIcons.AutoAwesome,
                        contentDescription = null,
                        tint = CreateEditorialColors.PureWhite,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    val ctaText = if (effectivePackCount > 1) {
                        pluralStringResource(
                            R.plurals.create_generate_pack_cta,
                            effectivePackCount,
                            effectivePackCount
                        )
                    } else {
                        stringResource(R.string.create_generate_cta)
                    }
                    ReedText(
                        text = ctaText,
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
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("create_cancel_generation_btn")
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

    if (uiState.showMeteredConfirmDialog) {
        MeteredPackConfirmDialog(
            packSize = uiState.selectedPackSize.coerceAtMost(uiState.remainingQueueSlots).coerceAtLeast(1),
            onDismiss = viewModel::dismissMeteredDialog,
            onConfirm = viewModel::confirmMeteredGeneration
        )
    }
}

@Composable
private fun BatchSummaryCard(
    summary: BatchGenerationSummary,
    onOpenNext: () -> Unit,
    onDismiss: () -> Unit
) {
    val titleRes = when {
        summary.wasCancelled -> R.string.create_batch_summary_cancelled_title
        summary.savedCount < summary.requestedCount -> R.string.create_batch_summary_partial_title
        else -> R.string.create_batch_summary_title
    }
    ReedSurface(
        shape = RoundedCornerShape(16.dp),
        color = CreateEditorialColors.CardWhite,
        border = BorderStroke(1.dp, CreateEditorialColors.CharcoalBlack),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("create_batch_summary_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            ReedText(
                text = stringResource(titleRes),
                style = ReedTheme.typography.labelSmall.copy(
                    letterSpacing = 1.4.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = CreateEditorialColors.CharcoalBlack
            )
            Spacer(modifier = Modifier.height(6.dp))
            ReedText(
                text = pluralStringResource(
                    R.plurals.create_batch_summary_saved,
                    summary.savedCount,
                    summary.savedCount,
                    summary.requestedCount
                ),
                style = ReedTheme.typography.bodyMedium.copy(
                    fontFeatureSettings = "tnum"
                ),
                color = CreateEditorialColors.CharcoalBlack
            )
            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ReedButton(
                    onClick = onDismiss,
                    shape = CircleShape,
                    containerColor = Color.Transparent,
                    border = BorderStroke(1.dp, CreateEditorialColors.GraphiteBorder),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("create_batch_done_btn")
                ) {
                    ReedText(
                        text = stringResource(R.string.create_batch_done),
                        style = ReedTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = CreateEditorialColors.CharcoalBlack,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (summary.firstCreatedId != null) {
                    ReedButton(
                        onClick = onOpenNext,
                        shape = CircleShape,
                        containerColor = CreateEditorialColors.CharcoalBlack,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("create_batch_open_next_btn")
                    ) {
                        ReedText(
                            text = stringResource(R.string.create_batch_open_next),
                            style = ReedTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = CreateEditorialColors.PureWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MeteredPackConfirmDialog(
    packSize: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val colors = ReedTheme.colors
    val reducedMotion = LocalReducedMotion.current
    val backdropAlpha = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val cardProgress = remember { Animatable(if (reducedMotion) 1f else 0f) }

    LaunchedEffect(reducedMotion) {
        if (reducedMotion) {
            backdropAlpha.snapTo(1f)
            cardProgress.snapTo(1f)
        } else {
            launch {
                backdropAlpha.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(ReedMotionDuration.DIALOG_BACKDROP, easing = EditorialEaseOut)
                )
            }
            launch {
                cardProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(ReedMotionDuration.DIALOG_CARD, easing = EditorialEaseOut)
                )
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = backdropAlpha.value }
                .background(Color.Black.copy(alpha = 0.55f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .padding(horizontal = 24.dp)
                .testTag("metered_pack_dialog_backdrop")
        ) {
            ReedSurface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .graphicsLayer {
                        val p = cardProgress.value
                        val scale = 0.94f + 0.06f * p
                        alpha = p
                        scaleX = scale
                        scaleY = scale
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .testTag("metered_pack_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(22.dp)
                ) {
                    ReedText(
                        text = stringResource(R.string.create_batch_metered_title),
                        style = ReedTheme.typography.labelSmall.copy(
                            letterSpacing = 1.4.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    ReedText(
                        text = stringResource(R.string.create_batch_metered_message, packSize),
                        style = ReedTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                        color = colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ReedButton(
                            onClick = onDismiss,
                            shape = CircleShape,
                            containerColor = colors.background,
                            border = BorderStroke(1.dp, colors.cardBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("metered_pack_cancel_btn")
                        ) {
                            ReedText(
                                text = stringResource(R.string.common_cancel),
                                style = ReedTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.textPrimary
                            )
                        }
                        ReedButton(
                            onClick = onConfirm,
                            shape = CircleShape,
                            containerColor = colors.accentDark,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("metered_pack_confirm_btn")
                        ) {
                            ReedText(
                                text = stringResource(R.string.create_batch_metered_confirm),
                                style = ReedTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.onAccentDark
                            )
                        }
                    }
                }
            }
        }
    }
}
