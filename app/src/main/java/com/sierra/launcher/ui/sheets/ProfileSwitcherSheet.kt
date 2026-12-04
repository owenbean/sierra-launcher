package com.sierra.launcher.ui.sheets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.sierra.launcher.data.db.ProfileEntity
import com.sierra.launcher.data.db.TriggerRuleEntity
import com.sierra.launcher.domain.engine.TriggerEvaluator
import com.sierra.launcher.ui.theme.ZunePalettes
import com.sierra.launcher.ui.theme.ZuneTheme
import com.sierra.launcher.ui.theme.zuneCased

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileSwitcherSheet(
    profiles: List<ProfileEntity>,
    activeProfile: ProfileEntity?,
    autoProfile: ProfileEntity?,
    isManualOverrideActive: Boolean,
    triggersByProfileId: Map<String, List<TriggerRuleEntity>>,
    onSelectManualOverride: (ProfileEntity) -> Unit,
    onClearManualOverride: () -> Unit,
    onOpenProfileSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = ZuneTheme.palette

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.sheetSurface,
        contentColor = palette.primaryText
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "profiles".zuneCased(),
                style = MaterialTheme.typography.headlineMedium,
                color = palette.primaryText
            )

            Text(
                text = if (isManualOverrideActive) {
                    "manual override active · stays locked until cleared or until automatic triggers change."
                        .zuneCased()
                } else {
                    "automatic context mode active · tap any profile for instant manual override."
                        .zuneCased()
                },
                style = MaterialTheme.typography.bodyMedium,
                color = palette.secondaryText
            )

            if (isManualOverrideActive) {
                OutlinedButton(
                    onClick = {
                        onClearManualOverride()
                        onDismiss()
                    },
                    border = BorderStroke(1.dp, palette.primaryAccent),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.primaryAccent),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val autoName = autoProfile?.name ?: "Default"
                    Text("resume automatic ($autoName)".zuneCased())
                }
            }

            profiles.sortedBy { it.priorityRank }.forEach { profile ->
                val isCurrentActive = profile.id == activeProfile?.id
                val isCurrentAuto = profile.id == autoProfile?.id
                val profilePalette = ZunePalettes.forPreset(profile.themePreset, profile.forcePureOledBlack)
                val enabledTriggers = triggersByProfileId[profile.id].orEmpty().filter { it.isEnabled }
                val triggerSubtitle = when {
                    isCurrentActive && isManualOverrideActive -> "active · manual override"
                    isCurrentActive -> "active · automatic"
                    isCurrentAuto -> "matched by current triggers"
                    enabledTriggers.isNotEmpty() -> enabledTriggers.joinToString(" · ") {
                        TriggerEvaluator.summarizeRule(it)
                    }
                    else -> "fallback / manual profile"
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isCurrentActive) palette.cardSurface else palette.sheetSurface,
                    border = BorderStroke(
                        width = if (isCurrentActive) 1.5.dp else 1.dp,
                        color = if (isCurrentActive) profilePalette.primaryAccent else palette.borderHairline
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            if (isManualOverrideActive && isCurrentAuto && profile.id == autoProfile?.id) {
                                onClearManualOverride()
                            } else {
                                onSelectManualOverride(profile)
                            }
                            onDismiss()
                        }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(profilePalette.primaryAccent)
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = profile.name.zuneCased(),
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.primaryText
                            )
                            Text(
                                text = triggerSubtitle.zuneCased(),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isCurrentActive) profilePalette.primaryAccent else palette.secondaryText
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = {
                        onDismiss()
                        onOpenProfileSettings()
                    }
                ) {
                    Text(
                        text = "manage profiles & triggers →".zuneCased(),
                        color = palette.primaryAccent
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
