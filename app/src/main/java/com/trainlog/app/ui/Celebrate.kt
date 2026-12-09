package com.trainlog.app.ui

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trainlog.app.data.GymSession
import com.trainlog.app.data.PrEvent
import com.trainlog.app.data.PrType
import com.trainlog.app.data.SetEntry
import kotlinx.coroutines.delay
import kotlin.math.roundToLong

private val Gold = Color(0xFFFFC233)

fun prValue(type: PrType, s: SetEntry): String {
    val set = (if (s.w == 0.0) "BW" else "${fmtNum(s.w)} kg") + " × ${s.r}"
    return when (type) {
        PrType.SET_VOLUME -> "$set = ${fmtNum(s.w * s.r)} kg"
        PrType.E1RM -> "${fmtNum(e1rm(s).roundToLong().toDouble())} kg  ($set)"
        else -> set
    }
}

/** The gold "New PR" banner that drops in at the top of the screen when you tick a record set. */
object PrBanner {
    var title by mutableStateOf("")
        private set
    var lines by mutableStateOf<List<String>>(emptyList())
        private set
    var visible by mutableStateOf(false)
    var stamp by mutableLongStateOf(0L)
        private set

    fun show(ctx: Context, exercise: String, types: List<PrType>, set: SetEntry) {
        title = exercise
        lines = types.map { "${it.label}: ${prValue(it, set)}" }
        stamp = System.nanoTime()
        visible = true
        buzz(ctx)
    }

    private fun buzz(ctx: Context) {
        val effect = VibrationEffect.createWaveform(longArrayOf(0, 60, 80, 60, 80, 160), -1)
        val v: Vibrator? = if (Build.VERSION.SDK_INT >= 31) ctx.getSystemService(VibratorManager::class.java)?.defaultVibrator
        else @Suppress("DEPRECATION") ctx.getSystemService(Vibrator::class.java)
        v?.vibrate(effect)
    }
}

@Composable
fun PrBannerHost(modifier: Modifier = Modifier) {
    LaunchedEffect(PrBanner.stamp) {
        if (PrBanner.visible) {
            delay(4000)
            PrBanner.visible = false
        }
    }
    AnimatedVisibility(
        visible = PrBanner.visible,
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
        modifier = modifier,
    ) {
        Row(
            Modifier
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .fillMaxWidth()
                .background(Color(0xFF2A2100), RoundedCornerShape(16.dp))
                .clickable { PrBanner.visible = false }
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("🏆", fontSize = 34.sp)
            Spacer(Modifier.width(12.dp))
            Column {
                Text("NEW PR · ${PrBanner.title}", color = Gold, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                PrBanner.lines.forEach { Text(it, color = Color.White, fontSize = 15.sp) }
            }
        }
    }
}

/** What's shown after you finish a workout. */
data class WorkoutSummary(val session: GymSession, val prs: List<PrEvent>, val streak: Int, val sessionsThisMonth: Int)

object FinishSummary {
    var current by mutableStateOf<WorkoutSummary?>(null)
}

@Composable
fun SummaryDialog(s: WorkoutSummary, onDismiss: () -> Unit) {
    val g = s.session
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (s.prs.isNotEmpty()) "🏆" else "💪", fontSize = 44.sp)
                Text("Workout complete", fontWeight = FontWeight.Bold)
                Text(g.title, color = Palette.Grey, fontSize = 15.sp)
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                    StatBox(if (g.durationMin < 1) "<1 min" else fmtMinutes(g.durationMin.toDouble()), "time")
                    StatBox("${g.totalSets}", "sets")
                    StatBox("${fmtNum(g.volume.roundToLong().toDouble())}", "kg lifted")
                }
                if (s.prs.isNotEmpty()) {
                    Column(
                        Modifier.fillMaxWidth().background(Color(0xFF2A2100), RoundedCornerShape(12.dp)).padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("${s.prs.size} new PR${if (s.prs.size > 1) "s" else ""}", color = Gold, fontWeight = FontWeight.Bold)
                        s.prs.groupBy { it.exercise }.forEach { (ex, list) ->
                            Column {
                                Text(ex, color = Color.White, fontWeight = FontWeight.SemiBold)
                                list.forEach { p -> Text("${p.type.label}: ${prValue(p.type, p.set)}", color = Palette.Grey, fontSize = 14.sp) }
                            }
                        }
                    }
                }
                Text(
                    (if (s.streak >= 2) "🔥 ${s.streak}-week streak · " else "") + "${ordinal(s.sessionsThisMonth)} workout this month",
                    color = Palette.Blue,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

private fun ordinal(n: Int): String {
    val suffix = if (n % 100 in 11..13) "th" else when (n % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }
    return "$n$suffix"
}
