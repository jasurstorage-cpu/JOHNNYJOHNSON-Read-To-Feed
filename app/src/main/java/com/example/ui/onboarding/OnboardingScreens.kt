package com.example.ui.onboarding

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import com.example.ui.theme.ReedIcons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.delay
import com.example.R
import com.example.data.local.AppLanguage
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.ReedButton
import com.example.ui.theme.ReedDivider
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIconButton
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTextButton
import com.example.ui.theme.ReedTextField
import com.example.ui.theme.ReedTheme
import com.example.ui.theme.reedMinTouchTarget

@Composable
fun OnboardingWelcomeScreen(
    onStartClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ReedTheme.colors.headerBackground)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_reed_rabbit),
                    contentDescription = stringResource(R.string.home_brand_title),
                    colorFilter = ColorFilter.tint(ReedTheme.colors.textPrimary),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(width = 64.dp, height = 46.dp)
                        .testTag("onboarding_welcome_rabbit")
                )

                Spacer(modifier = Modifier.height(16.dp))

                ReedText(
                    text = stringResource(R.string.home_brand_title),
                    style = ReedTheme.typography.headlineLarge.copy(
                        fontSize = 36.sp,
                        letterSpacing = (-0.6).sp
                    ),
                    color = ReedTheme.colors.textPrimary,
                    modifier = Modifier.testTag("onboarding_welcome_title")
                )
            }
        }

        ReedSurface(
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = ReedTheme.colors.background,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding(),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 600.dp)
                        .padding(horizontal = 24.dp, vertical = 28.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                    ) {
                        ReedText(
                            text = stringResource(R.string.onboarding_welcome_headline),
                            style = if (LocalAppLanguage.current == AppLanguage.RUSSIAN) {
                                ReedTheme.typography.headlineMedium
                            } else {
                                ReedTheme.typography.headlineMedium.copy(
                                    fontSize = 26.sp,
                                    lineHeight = 32.sp
                                )
                            },
                            color = ReedTheme.colors.textPrimary
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        ReedText(
                            text = stringResource(R.string.onboarding_welcome_subtitle),
                            style = ReedTheme.typography.bodyLarge,
                            color = ReedTheme.colors.textSecondary
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    ReedButton(
                        onClick = onStartClick,
                        shape = CircleShape,
                        containerColor = ReedTheme.colors.accentDark,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .testTag("onboarding_start_btn")
                    ) {
                        ReedText(
                            text = stringResource(R.string.onboarding_start_cta),
                            style = ReedTheme.typography.titleMedium.copy(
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
fun OnboardingLanguageScreen(
    selectedLanguage: AppLanguage,
    onLanguageSelected: (AppLanguage) -> Unit,
    onContinueClick: () -> Unit,
    onBackClick: () -> Unit
) {
    BackHandler(onBack = onBackClick)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ReedTheme.colors.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                OnboardingTopBar(
                    stepNumber = 2,
                    totalSteps = 3,
                    onBackClick = onBackClick,
                    backTestTag = "onboarding_language_back_btn"
                )

                Spacer(modifier = Modifier.height(16.dp))

                ReedText(
                    text = stringResource(R.string.onboarding_language_title),
                    style = if (LocalAppLanguage.current == AppLanguage.RUSSIAN) {
                        ReedTheme.typography.headlineLarge
                    } else {
                        ReedTheme.typography.headlineLarge.copy(
                            fontSize = 30.sp,
                            letterSpacing = (-0.6).sp
                        )
                    },
                    color = ReedTheme.colors.textPrimary,
                    modifier = Modifier.testTag("onboarding_language_title")
                )

                Spacer(modifier = Modifier.height(8.dp))

                ReedText(
                    text = stringResource(R.string.onboarding_language_subtitle),
                    style = ReedTheme.typography.bodyMedium,
                    color = ReedTheme.colors.textSecondary
                )

                Spacer(modifier = Modifier.height(24.dp))

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    AppLanguage.entries.forEach { language ->
                        val isSelected = selectedLanguage == language
                        val subtitleRes = when (language) {
                            AppLanguage.ENGLISH -> R.string.onboarding_language_en_desc
                            AppLanguage.RUSSIAN -> R.string.onboarding_language_ru_desc
                        }
                        ReedSurface(
                            onClick = { onLanguageSelected(language) },
                            shape = RoundedCornerShape(20.dp),
                            color = if (isSelected) {
                                ReedTheme.colors.accentDark
                            } else {
                                ReedTheme.colors.surface
                            },
                            border = if (isSelected) {
                                null
                            } else {
                                BorderStroke(1.dp, ReedTheme.colors.borderStrong)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .reedMinTouchTarget()
                                .testTag("onboarding_language_${language.tag}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 18.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 12.dp)
                                ) {
                                    ReedText(
                                        text = language.nativeDisplayName,
                                        style = ReedTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = if (isSelected) {
                                            ReedTheme.colors.onAccentDark
                                        } else {
                                            ReedTheme.colors.textPrimary
                                        }
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    ReedText(
                                        text = stringResource(subtitleRes),
                                        style = ReedTheme.typography.bodySmall,
                                        color = if (isSelected) {
                                            ReedTheme.colors.onAccentDark.copy(alpha = 0.78f)
                                        } else {
                                            ReedTheme.colors.textSecondary
                                        }
                                    )
                                }

                                if (isSelected) {
                                    ReedIcon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = ReedTheme.colors.onAccentDark,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            ReedButton(
                onClick = onContinueClick,
                shape = CircleShape,
                containerColor = ReedTheme.colors.accentDark,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("onboarding_language_continue_btn")
            ) {
                ReedText(
                    text = stringResource(R.string.onboarding_continue_cta),
                    style = ReedTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = ReedTheme.colors.onAccentDark
                )
            }
        }
    }
}

@Composable
fun OnboardingApiKeyScreen(
    initialApiKey: String,
    onBackClick: () -> Unit,
    onSaveAndContinue: (String) -> Unit,
    onSkipClick: () -> Unit,
    saveError: Boolean = false,
    onClearSaveError: () -> Unit = {}
) {
    BackHandler(onBack = onBackClick)

    // Keep sensitive API keys strictly in memory; never serialize into savedInstanceState Bundle.
    var apiKeyInput by remember { mutableStateOf(initialApiKey) }
    var hasUserEdited by remember { mutableStateOf(false) }
    var isKeyVisible by remember { mutableStateOf(false) }
    var showEmptyHint by rememberSaveable { mutableStateOf(false) }
    var isSubmitting by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(initialApiKey) {
        if (!hasUserEdited && apiKeyInput.isEmpty() && initialApiKey.isNotEmpty()) {
            apiKeyInput = initialApiKey
        }
    }

    LaunchedEffect(saveError) {
        if (saveError) {
            isSubmitting = false
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        isSubmitting = false
    }

    LaunchedEffect(isSubmitting) {
        if (isSubmitting) {
            delay(3_000L)
            isSubmitting = false
        }
    }

    val submitKey: () -> Unit = {
        val trimmed = apiKeyInput.trim()
        if (trimmed.isEmpty()) {
            showEmptyHint = true
        } else if (!isSubmitting) {
            isSubmitting = true
            apiKeyInput = trimmed
            onSaveAndContinue(trimmed)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ReedTheme.colors.headerBackground)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 24.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
            ) {
                OnboardingTopBar(
                    stepNumber = 3,
                    totalSteps = 3,
                    onBackClick = onBackClick,
                    backTestTag = "onboarding_api_key_back_btn"
                )

                Spacer(modifier = Modifier.height(10.dp))

                ReedText(
                    text = stringResource(R.string.onboarding_apikey_title),
                    style = if (LocalAppLanguage.current == AppLanguage.RUSSIAN) {
                        ReedTheme.typography.headlineLarge
                    } else {
                        ReedTheme.typography.headlineLarge.copy(
                            fontSize = 30.sp,
                            letterSpacing = (-0.6).sp
                        )
                    },
                    color = ReedTheme.colors.textPrimary,
                    modifier = Modifier.testTag("onboarding_api_key_title")
                )
            }
        }

        ReedSurface(
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = ReedTheme.colors.background,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .imePadding(),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 600.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp, vertical = 22.dp)
                ) {
                    ReedText(
                        text = stringResource(R.string.onboarding_apikey_subtitle),
                        style = ReedTheme.typography.bodyMedium,
                        color = ReedTheme.colors.textSecondary
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    ReedSurface(
                        shape = RoundedCornerShape(20.dp),
                        color = ReedTheme.colors.surface,
                        border = BorderStroke(1.dp, ReedTheme.colors.borderSubtle),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_api_key_instructions")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(11.dp)
                        ) {
                            ReedText(
                                text = stringResource(R.string.onboarding_apikey_steps_title),
                                style = ReedTheme.typography.labelSmall.copy(
                                    letterSpacing = 1.1.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = ReedTheme.colors.textSecondary
                            )

                            InstructionStepRow(
                                number = "1",
                                text = stringResource(R.string.onboarding_apikey_step_1),
                                modifier = Modifier.testTag("onboarding_api_key_step_1")
                            )
                            InstructionStepRow(
                                number = "2",
                                text = stringResource(R.string.onboarding_apikey_step_2),
                                modifier = Modifier.testTag("onboarding_api_key_step_2")
                            )
                            InstructionStepRow(
                                number = "3",
                                text = stringResource(R.string.onboarding_apikey_step_3),
                                modifier = Modifier.testTag("onboarding_api_key_step_3")
                            )
                            InstructionStepRow(
                                number = "4",
                                text = stringResource(R.string.onboarding_apikey_step_4),
                                modifier = Modifier.testTag("onboarding_api_key_step_4")
                            )

                            ReedDivider(color = ReedTheme.colors.borderSubtle)

                            ReedText(
                                text = stringResource(R.string.onboarding_apikey_security_note),
                                style = ReedTheme.typography.bodySmall,
                                color = ReedTheme.colors.textSecondary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    ReedText(
                        text = stringResource(R.string.onboarding_apikey_input_label),
                        style = ReedTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = ReedTheme.colors.textPrimary
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    ReedTextField(
                        value = apiKeyInput,
                        onValueChange = {
                            hasUserEdited = true
                            apiKeyInput = it
                            showEmptyHint = false
                            if (saveError) onClearSaveError()
                        },
                        enabled = !isSubmitting,
                        placeholder = {
                            ReedText(
                                text = stringResource(R.string.onboarding_apikey_placeholder),
                                style = ReedTheme.typography.bodyLarge,
                                color = ReedTheme.colors.textSecondary
                            )
                        },
                        singleLine = true,
                        visualTransformation = if (isKeyVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Ascii,
                            imeAction = ImeAction.Done,
                            autoCorrectEnabled = false
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = { submitKey() }
                        ),
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (apiKeyInput.isNotEmpty()) {
                                    ReedIconButton(
                                        onClick = {
                                            hasUserEdited = true
                                            apiKeyInput = ""
                                            showEmptyHint = false
                                        },
                                        enabled = !isSubmitting,
                                        modifier = Modifier.testTag("onboarding_api_key_clear_btn")
                                    ) {
                                        ReedIcon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = stringResource(R.string.onboarding_apikey_clear),
                                            tint = ReedTheme.colors.textSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                ReedIconButton(
                                    onClick = { isKeyVisible = !isKeyVisible },
                                    modifier = Modifier.testTag("onboarding_api_key_visibility_btn")
                                ) {
                                    ReedIcon(
                                        imageVector = if (isKeyVisible) {
                                            ReedIcons.VisibilityOff
                                        } else {
                                            ReedIcons.Visibility
                                        },
                                        contentDescription = if (isKeyVisible) {
                                            stringResource(R.string.settings_hide_api_key)
                                        } else {
                                            stringResource(R.string.settings_show_api_key)
                                        },
                                        tint = ReedTheme.colors.textSecondary
                                    )
                                }
                            }
                        },
                        shape = RoundedCornerShape(18.dp),
                        containerColor = ReedTheme.colors.surface,
                        focusedBorderColor = ReedTheme.colors.accentDark,
                        unfocusedBorderColor = ReedTheme.colors.borderStrong,
                        textColor = ReedTheme.colors.textPrimary,
                        cursorColor = ReedTheme.colors.accentDark,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_api_key_input")
                    )

                    if (showEmptyHint) {
                        Spacer(modifier = Modifier.height(8.dp))
                        ReedText(
                            text = stringResource(R.string.onboarding_apikey_empty_hint),
                            style = ReedTheme.typography.bodySmall,
                            color = ReedTheme.colors.textPrimary,
                            modifier = Modifier.testTag("onboarding_api_key_empty_hint")
                        )
                    } else if (saveError) {
                        Spacer(modifier = Modifier.height(8.dp))
                        ReedText(
                            text = stringResource(R.string.settings_api_key_save_error),
                            style = ReedTheme.typography.bodySmall,
                            color = ReedTheme.colors.textPrimary,
                            modifier = Modifier.testTag("onboarding_api_key_save_error")
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    ReedButton(
                        onClick = submitKey,
                        enabled = !isSubmitting,
                        shape = CircleShape,
                        containerColor = ReedTheme.colors.accentDark,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("onboarding_api_key_save_btn")
                    ) {
                        ReedText(
                            text = stringResource(R.string.onboarding_apikey_save_cta),
                            style = ReedTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = ReedTheme.colors.onAccentDark
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    ReedTextButton(
                        onClick = {
                            if (!isSubmitting) {
                                isSubmitting = true
                                onSkipClick()
                            }
                        },
                        enabled = !isSubmitting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .reedMinTouchTarget()
                            .testTag("onboarding_api_key_skip_btn")
                    ) {
                        ReedText(
                            text = stringResource(R.string.onboarding_apikey_skip_cta),
                            style = ReedTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = ReedTheme.colors.textSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingTopBar(
    stepNumber: Int,
    totalSteps: Int,
    onBackClick: () -> Unit,
    backTestTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        ReedIconButton(
            onClick = onBackClick,
            modifier = Modifier
                .size(48.dp)
                .testTag(backTestTag)
        ) {
            ReedIcon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.common_back),
                tint = ReedTheme.colors.textPrimary
            )
        }

        ReedSurface(
            shape = CircleShape,
            color = ReedTheme.colors.surfaceSoft,
            border = BorderStroke(1.dp, ReedTheme.colors.borderSubtle)
        ) {
            ReedText(
                text = stringResource(R.string.onboarding_step_label, stepNumber, totalSteps),
                style = ReedTheme.typography.labelSmall.copy(
                    letterSpacing = 1.0.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = ReedTheme.colors.textPrimary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun InstructionStepRow(
    number: String,
    text: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        ReedSurface(
            shape = CircleShape,
            color = ReedTheme.colors.accentDark,
            modifier = Modifier.size(22.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                ReedText(
                    text = number,
                    style = ReedTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    color = ReedTheme.colors.onAccentDark
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        ReedText(
            text = text,
            style = ReedTheme.typography.bodyMedium,
            color = ReedTheme.colors.textPrimary,
            modifier = Modifier.weight(1f)
        )
    }
}
