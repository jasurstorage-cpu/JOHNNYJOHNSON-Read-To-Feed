package com.example.ui.leaderboard

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.ReedButton
import com.example.ui.theme.ReedCircularProgressIndicator
import com.example.ui.theme.ReedDivider
import com.example.ui.theme.ReedIcon
import com.example.ui.theme.ReedIconButton
import com.example.ui.theme.ReedSurface
import com.example.ui.theme.ReedText
import com.example.ui.theme.ReedTheme

@Composable
fun LeaderboardOnboardingModalOverlay(
    isSigningIn: Boolean,
    onSignInClick: () -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.42f))
            .pointerInput(onDismiss) { detectTapGestures { onDismiss() } }
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp)
            .testTag("leaderboard_prompt_backdrop"),
        contentAlignment = Alignment.Center
    ) {
        ReedSurface(
            shape = RoundedCornerShape(16.dp),
            color = ReedTheme.colors.surface,
            border = BorderStroke(1.dp, ReedTheme.colors.cardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .pointerInput(Unit) { detectTapGestures {} }
                .testTag("leaderboard_prompt_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        LeaderboardAvatarBadge(
                            iconIndex = 0,
                            colorIndex = 0,
                            size = 38.dp,
                            contentDescription = null
                        )
                        ReedText(
                            text = stringResource(R.string.leaderboard_prompt_eyebrow),
                            style = ReedTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.2.sp
                            ),
                            color = ReedTheme.colors.textSecondary
                        )
                    }

                    ReedIconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("leaderboard_prompt_close_btn")
                    ) {
                        ReedIcon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.leaderboard_prompt_back_desc),
                            tint = ReedTheme.colors.textSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                ReedDivider(color = ReedTheme.colors.borderSubtle)
                Spacer(modifier = Modifier.height(14.dp))

                ReedText(
                    text = stringResource(R.string.leaderboard_prompt_title),
                    style = ReedTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    color = ReedTheme.colors.textPrimary,
                    modifier = Modifier.testTag("leaderboard_prompt_title")
                )

                Spacer(modifier = Modifier.height(8.dp))

                ReedText(
                    text = stringResource(R.string.leaderboard_prompt_body),
                    style = ReedTheme.typography.bodyMedium.copy(
                        lineHeight = 20.sp
                    ),
                    color = ReedTheme.colors.textSecondary,
                    modifier = Modifier.testTag("leaderboard_prompt_body")
                )

                Spacer(modifier = Modifier.height(18.dp))

                ReedButton(
                    onClick = onSignInClick,
                    enabled = !isSigningIn,
                    shape = CircleShape,
                    containerColor = ReedTheme.colors.accentDark,
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("leaderboard_prompt_signin_btn")
                ) {
                    if (isSigningIn) {
                        ReedCircularProgressIndicator(
                            color = ReedTheme.colors.onAccentDark,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    ReedText(
                        text = stringResource(R.string.leaderboard_sign_in_google),
                        style = ReedTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = ReedTheme.colors.onAccentDark
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                ReedSurface(
                    onClick = onDismiss,
                    shape = CircleShape,
                    color = ReedTheme.colors.background,
                    border = BorderStroke(1.dp, ReedTheme.colors.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("leaderboard_prompt_not_now_btn")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        ReedText(
                            text = stringResource(R.string.leaderboard_prompt_not_now),
                            style = ReedTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = ReedTheme.colors.textPrimary
                        )
                    }
                }
            }
        }
    }
}
