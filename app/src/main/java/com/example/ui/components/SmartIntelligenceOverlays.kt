package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.game.BoosterType
import com.example.intelligence.AlgorithmFlags
import com.example.intelligence.BoosterSuggestion
import com.example.intelligence.ComebackOffer
import com.example.intelligence.SmartIntelligenceDebugSnapshot

/**
 * Optional, non-intrusive booster recommendation pill shown ONLY when
 * estimated failure probability > 80% and the player owns an eligible booster.
 * Never auto-consumes or auto-purchases any booster.
 */
@Composable
fun SmartBoosterSuggestionBanner(
    suggestion: BoosterSuggestion?,
    onSelectSuggestedBooster: (BoosterType) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = suggestion != null,
        enter = fadeIn() + slideInVertically { -it / 2 },
        exit = fadeOut(),
        modifier = modifier
    ) {
        if (suggestion != null) {
            val emoji = when (suggestion.boosterType) {
                BoosterType.ColorBlast -> "🌈"
                BoosterType.Hammer -> "🔨"
                BoosterType.Shuffle -> "🔀"
                BoosterType.ExtraMoves -> "➕"
                BoosterType.MagicWand -> "🪄"
                BoosterType.CosmicBlast -> "☄️"
                else -> "✨"
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF28134A).copy(alpha = 0.94f),
                border = BorderStroke(1.5.dp, Color(0xFFFFD54F)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("smart_booster_suggestion_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(emoji, fontSize = 18.sp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = suggestion.message,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Button(
                        onClick = { onSelectSuggestedBooster(suggestion.boosterType) },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFD54F)),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .height(34.dp)
                            .testTag("smart_booster_try_button")
                    ) {
                        Text(
                            text = "Try",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            color = Color(0xFF3E2723)
                        )
                    }
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(34.dp)
                            .testTag("smart_booster_dismiss_button"),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
                    ) {
                        Text("✕", fontSize = 12.sp, color = Color.White.copy(alpha = 0.75f))
                    }
                }
            }
        }
    }
}

/**
 * Optional Welcome-Back / Comeback card on HomeScreen for 24h, 3-day, and 7-day returning players.
 */
@Composable
fun SmartComebackOfferCard(
    offer: ComebackOffer?,
    onClaim: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = offer != null && !offer.isClaimed,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        if (offer != null && !offer.isClaimed) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                border = BorderStroke(1.5.dp, Color(0xFFFFD54F)),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
                    .testTag("smart_comeback_offer_card")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFF3C1361), Color(0xFF6A1B9A), Color(0xFF880E4F))
                            )
                        )
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "🎁 ${offer.tier.title}",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFFFFD54F)
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = offer.tier.subtitle,
                                fontSize = 11.sp,
                                color = Color.White.copy(alpha = 0.92f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Button(
                                onClick = onClaim,
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E676)),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .height(38.dp)
                                    .testTag("smart_comeback_claim_button")
                            ) {
                                Text(
                                    text = "CLAIM",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color(0xFF0A2E1C)
                                )
                            }
                            TextButton(
                                onClick = onDismiss,
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                                modifier = Modifier.size(34.dp)
                            ) {
                                Text("✕", fontSize = 12.sp, color = Color.White.copy(alpha = 0.75f))
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Developer-only Smart Match-3 Engine V2.0 Debug Panel.
 * Activated via Triple-D (press D 3× within 2s) or developer-only button inside Admin Console.
 * Never exposed to normal Play Store players.
 */
@Composable
fun SmartDebugPanelDialog(
    snapshot: SmartIntelligenceDebugSnapshot,
    onDismiss: () -> Unit,
    onResetStats: () -> Unit,
    onSimulateFailure: () -> Unit,
    onSimulateWin: () -> Unit,
    onSimulateReturning: () -> Unit,
    onSimulateHighChurn: () -> Unit,
    onTestReviveCooldown: () -> Unit,
    onValidateCurrentBoard: () -> Unit,
    onUpdateFlags: ((AlgorithmFlags) -> AlgorithmFlags) -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF120B24)),
            border = BorderStroke(1.5.dp, Color(0xFF7C4DFF)),
            modifier = Modifier
                .safeDrawingPadding()
                .fillMaxWidth(0.95f)
                .widthIn(max = 560.dp)
                .padding(vertical = 12.dp)
                .testTag("smart_debug_panel_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "🧠 SMART ENGINE V2.5 DEBUG",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Black,
                            color = Color(0xFFFFD54F)
                        )
                        Text(
                            text = "Developer-Only Telemetry (Shortcut: D×3 in 2s)",
                            fontSize = 10.5.sp,
                            color = Color(0xFFB39DDB)
                        )
                    }
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("smart_debug_close_button")
                    ) {
                        Text("CLOSE ✕", color = Color(0xFFFF8A80), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.14f), modifier = Modifier.padding(vertical = 8.dp))

                // 17 Core Metrics
                DebugMetricRow("Value Score", "${snapshot.valueScore} / 100")
                DebugMetricRow("Churn Risk", "${snapshot.churnRisk} / 100")
                DebugMetricRow("Player Segment", snapshot.playerSegment.name)
                DebugMetricRow("Difficulty Mode", snapshot.difficultyMode.name)
                DebugMetricRow("Consecutive Failures", "${snapshot.consecutiveFailures}")
                DebugMetricRow("Consecutive Wins", "${snapshot.consecutiveWins}")
                DebugMetricRow("Revive Decline / Cooldown", "${snapshot.reviveDeclineCount} declines • ${snapshot.reviveCooldownLevels} lvls")
                DebugMetricRow("Booster Recommendation", snapshot.boosterRecommendation)
                DebugMetricRow("Easy-Match Adjustment", "${"%+.0f".format(snapshot.easyMatchAdjustmentPercent)}%")
                DebugMetricRow("Extra Moves", "+${snapshot.extraMoves}")
                DebugMetricRow("Legal Moves", "${snapshot.legalMovesCount}")
                DebugMetricRow("Board Seed", "${snapshot.boardSeed}")
                DebugMetricRow("Board Validation", snapshot.boardValidationStatus)
                DebugMetricRow("Ad Eligibility", snapshot.adEligibility)
                DebugMetricRow("Interstitial Wins Counter", "${snapshot.interstitialFrequencyCounter} / 3")
                DebugMetricRow("Comeback Reward Status", snapshot.comebackRewardStatus)
                DebugMetricRow("Mid-Level Quit Counter", "${snapshot.midLevelQuitCounter} / 3")
                DebugMetricRow("Anti-Frustration Score", "${snapshot.antiFrustrationScore} / 100")
                DebugMetricRow(
                    "Perf / Fairness",
                    "Gen ${snapshot.performance.lastBoardGenerationMs}ms (avg ${snapshot.performance.averageBoardGenerationMs}ms), " +
                        "Mem ${snapshot.performance.approxMemoryUsedMb}MB | E:${snapshot.fairness.easierAdjustmentsCount} " +
                        "B:${snapshot.fairness.balancedBoardsCount} H:${snapshot.fairness.harderAdjustmentsCount}"
                )
                DebugMetricRow("Tactical Best Move", snapshot.bestTacticalMoveSummary)
                DebugMetricRow("Combo Momentum", "${snapshot.momentumState} • Eff ${snapshot.moveEfficiencyPercent}%")
                DebugMetricRow(
                    "Refill Balance / Bias",
                    "${snapshot.colorBalancePercent}% • Bias ${"%+.0f".format(snapshot.activeRefillBiasPercent)}%"
                )
                DebugMetricRow("Stuck / Invalid Swaps", "${snapshot.consecutiveInvalidSwaps} consecutive")

                HorizontalDivider(color = Color.White.copy(alpha = 0.14f), modifier = Modifier.padding(vertical = 10.dp))

                Text(
                    text = "SIMULATION & VALIDATION CONTROLS",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFF80D8FF)
                )
                Spacer(modifier = Modifier.height(6.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    DebugActionButton("Sim Fail", Color(0xFFE53935), onSimulateFailure, Modifier.weight(1f))
                    DebugActionButton("Sim Win", Color(0xFF43A047), onSimulateWin, Modifier.weight(1f))
                    DebugActionButton("Reset Stats", Color(0xFF546E7A), onResetStats, Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    DebugActionButton("Sim Return 3d", Color(0xFF8E24AA), onSimulateReturning, Modifier.weight(1f))
                    DebugActionButton("High Churn", Color(0xFFFB8C00), onSimulateHighChurn, Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    DebugActionButton("Test Revive CD", Color(0xFF3949AB), onTestReviveCooldown, Modifier.weight(1f))
                    DebugActionButton("Validate Board", Color(0xFF00897B), onValidateCurrentBoard, Modifier.weight(1f))
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.14f), modifier = Modifier.padding(vertical = 10.dp))

                Text(
                    text = "ALGORITHM MODULE TOGGLES",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFF80D8FF)
                )
                Spacer(modifier = Modifier.height(4.dp))

                val flags = snapshot.flags
                DebugToggleRow("Player Value Prediction", flags.playerPredictionEnabled) { v ->
                    onUpdateFlags { it.copy(playerPredictionEnabled = v) }
                }
                DebugToggleRow("Fair Adaptive Difficulty", flags.fairDifficultyEnabled) { v ->
                    onUpdateFlags { it.copy(fairDifficultyEnabled = v) }
                }
                DebugToggleRow("Board Quality Validator", flags.boardValidationEnabled) { v ->
                    onUpdateFlags { it.copy(boardValidationEnabled = v) }
                }
                DebugToggleRow("Smart Ad Controller", flags.smartAdTimingEnabled) { v ->
                    onUpdateFlags { it.copy(smartAdTimingEnabled = v) }
                }
                DebugToggleRow("Session Intelligence", flags.sessionIntelligenceEnabled) { v ->
                    onUpdateFlags { it.copy(sessionIntelligenceEnabled = v) }
                }
                DebugToggleRow("Booster Recommendations", flags.boosterRecommendationsEnabled) { v ->
                    onUpdateFlags { it.copy(boosterRecommendationsEnabled = v) }
                }
                DebugToggleRow("Mid-Level Quit Recovery", flags.midLevelQuitRecoveryEnabled) { v ->
                    onUpdateFlags { it.copy(midLevelQuitRecoveryEnabled = v) }
                }
                DebugToggleRow("Anti-Frustration Engine", flags.antiFrustrationEnabled) { v ->
                    onUpdateFlags { it.copy(antiFrustrationEnabled = v) }
                }
            }
        }
    }
}

@Composable
private fun DebugMetricRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = Color(0xFFB39DDB),
            modifier = Modifier.weight(0.45f)
        )
        Text(
            text = value,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            modifier = Modifier.weight(0.55f)
        )
    }
}

@Composable
private fun DebugActionButton(
    label: String,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, color),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White, containerColor = color.copy(alpha = 0.28f)),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 4.dp),
        modifier = modifier.height(36.dp)
    ) {
        Text(label, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun DebugToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 1.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 11.5.sp, color = Color.White)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFFFFD54F),
                checkedTrackColor = Color(0xFF7C4DFF)
            )
        )
    }
}
