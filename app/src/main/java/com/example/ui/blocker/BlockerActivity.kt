package com.example.ui.blocker

import android.content.Intent
import android.graphics.drawable.Drawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.example.MainActivity
import com.example.R
import com.example.ui.components.GlassCard
import com.example.ui.theme.StrictBlockerTheme

class BlockerActivity : ComponentActivity() {

    companion object {
        const val EXTRA_PACKAGE_NAME = "extra_package_name"
        const val EXTRA_APP_NAME = "extra_app_name"
        const val EXTRA_NEXT_ALLOWED = "extra_next_allowed"

        const val EXTRA_BLOCK_TYPE = "extra_block_type"
        const val EXTRA_ADULT_LAYER = "extra_adult_layer"
        const val EXTRA_ADULT_REASON = "extra_adult_reason"
        const val EXTRA_ADULT_COOLDOWN_SECONDS = "extra_adult_cooldown_seconds"

        const val BLOCK_TYPE_SCHEDULE = "SCHEDULE"
        const val BLOCK_TYPE_ADULT = "ADULT_CONTENT"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val packageName = intent.getStringExtra(EXTRA_PACKAGE_NAME) ?: ""
        val appName = intent.getStringExtra(EXTRA_APP_NAME) ?: "Restricted App"
        val nextAllowed = intent.getStringExtra(EXTRA_NEXT_ALLOWED) ?: getString(R.string.blocker_no_upcoming)
        val blockType = intent.getStringExtra(EXTRA_BLOCK_TYPE) ?: BLOCK_TYPE_SCHEDULE
        val adultLayer = intent.getStringExtra(EXTRA_ADULT_LAYER) ?: "18+ Adult Protection Shield"
        val adultReason = intent.getStringExtra(EXTRA_ADULT_REASON) ?: "18+ Adult Content Blocked"
        val adultCooldownSeconds = intent.getIntExtra(EXTRA_ADULT_COOLDOWN_SECONDS, 60).coerceIn(30, 300)

        val appIcon: Drawable? = try {
            if (packageName.isNotEmpty()) packageManager.getApplicationIcon(packageName) else null
        } catch (_: Exception) {
            null
        }

        setContent {
            StrictBlockerTheme {
                // During an adult-content cooldown Back is intentionally ignored.
                BackHandler {
                    if (blockType != BLOCK_TYPE_ADULT) navigateHome()
                }

                if (blockType == BLOCK_TYPE_ADULT) {
                    AdultBlockerScreen(
                        appName = appName,
                        layer = adultLayer,
                        reason = adultReason,
                        cooldownSeconds = adultCooldownSeconds,
                        onGoHome = { navigateHome() }
                    )
                } else {
                    BlockerScreen(
                        appName = appName,
                        packageName = packageName,
                        nextAllowed = nextAllowed,
                        appIcon = appIcon,
                        onGoHome = { navigateHome() },
                        onViewSchedule = { navigateToSchedule(packageName) }
                    )
                }
            }
        }
    }

    private fun navigateHome() {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        startActivity(homeIntent)
        finish()
    }

    private fun navigateToSchedule(packageName: String) {
        val scheduleIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_TARGET_PACKAGE, packageName)
        }
        startActivity(scheduleIntent)
        finish()
    }
}

/**
 * Clean, neutral, non-shaming 18+ Adult Content Block Screen.
 * Fully theme-aware with light and dark mode glass surfaces.
 * Never displays explicit text, search queries, or thumbnails.
 */
@Composable
fun AdultBlockerScreen(
    appName: String,
    layer: String,
    reason: String,
    cooldownSeconds: Int,
    onGoHome: () -> Unit
) {
    var remainingSeconds by remember { mutableIntStateOf(cooldownSeconds) }
    LaunchedEffect(cooldownSeconds) {
        while (remainingSeconds > 0) {
            delay(1_000)
            remainingSeconds--
        }
    }

    Box(
        modifier = Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().widthIn(max = 500.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier.size(82.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Shield, contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(38.dp))
            }
            Text(
                text = "Protected browsing",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("blocker_screen_title")
            )
            Text(
                text = "This page was stopped by your content protection settings.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            GlassCard(modifier = Modifier.fillMaxWidth(),
                variant = com.example.ui.components.GlassVariant.Standard) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("PROTECTION LAYER", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    Text(layer, style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                    Text("Detected in ${appName}", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text(
                text = if (remainingSeconds > 0) "Return available in ${remainingSeconds}s"
                    else "You can return to your home screen.",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onGoHome,
                enabled = remainingSeconds == 0,
                modifier = Modifier.fillMaxWidth().height(54.dp).testTag("blocker_btn_home"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Default.Home, contentDescription = null, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (remainingSeconds > 0) "Please wait" else "Return to Home",
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun BlockerScreen(
    appName: String,
    packageName: String,
    nextAllowed: String,
    appIcon: Drawable?,
    onGoHome: () -> Unit,
    onViewSchedule: () -> Unit
) {
    BoxWithConstraints(
        modifier = Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background).padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        if (maxWidth >= 760.dp) {
            Row(
                modifier = Modifier.widthIn(max = 1_080.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(48.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BlockerHero(modifier = Modifier.weight(0.9f))
                Column(modifier = Modifier.weight(1.1f),
                    verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    BlockedAppSummary(appName = appName, appIcon = appIcon, nextAllowed = nextAllowed)
                    BlockerActions(onGoHome = onGoHome, onViewSchedule = onViewSchedule)
                }
            }
        } else {
            Column(
                modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                BlockerHero(modifier = Modifier.fillMaxWidth())
                BlockedAppSummary(appName = appName, appIcon = appIcon, nextAllowed = nextAllowed)
                BlockerActions(onGoHome = onGoHome, onViewSchedule = onViewSchedule)
            }
        }
    }
}

@Composable
private fun BlockerHero(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier.size(82.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.Lock, contentDescription = null,
                tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
        }
        Text("STRICT BLOCKER", style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Text(
            text = "This app is paused",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag("blocker_screen_title")
        )
        Text(
            text = "It's outside your allowed hours. Your schedule will open access again automatically.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun BlockedAppSummary(appName: String, appIcon: Drawable?, nextAllowed: String) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        variant = com.example.ui.components.GlassVariant.Standard
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (appIcon != null) {
                    val bitmap = remember(appIcon) {
                        try { appIcon.toBitmap(128, 128).asImageBitmap() } catch (_: Exception) { null }
                    }
                    if (bitmap != null) {
                        Image(bitmap = bitmap, contentDescription = appName,
                            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(13.dp)))
                    } else {
                        FallbackIcon()
                    }
                } else {
                    FallbackIcon()
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("PAUSED APP", style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                    Text(appName, style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1)
                }
            }
            Box(modifier = Modifier.fillMaxWidth().height(1.dp)
                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)))
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.CalendarMonth, contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(7.dp))
                    Text("AVAILABLE AGAIN", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                }
                Text(nextAllowed, style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
private fun BlockerActions(onGoHome: () -> Unit, onViewSchedule: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(
            onClick = onGoHome,
            modifier = Modifier.fillMaxWidth().height(54.dp).testTag("blocker_btn_home"),
            shape = RoundedCornerShape(16.dp)
        ) {
            Icon(Icons.Default.Home, contentDescription = null, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(8.dp))
            Text("Return to Home", style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold)
        }
        OutlinedButton(
            onClick = onViewSchedule,
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("blocker_btn_view_schedule"),
            shape = RoundedCornerShape(15.dp)
        ) {
            Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("View schedule")
        }
    }
}

@Composable
private fun FallbackIcon() {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Default.Lock,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp)
        )
    }
}
