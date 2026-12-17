
package com.archwave.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.archwave.app.audio.AudioCaptureService
import com.archwave.app.ui.theme.ArchWaveTheme
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private val Accent = Color(0xFF8FA8FF)
private val VisualizerWhite = Color(0xFFE8EAF0)
private val DarkBackground = Color(0xFF090A0C)
private val LightBackground = Color(0xFFF0F1F6)

enum class VisualizerMode(val title: String, val description: String) {
    DOTS("Dot Matrix", "Minimal dot-based visualization"),
    WAVE("Waveform", "Smooth audio waveform"),
    SPECTRUM("Spectrum", "Frequency level bars"),
    CIRCULAR("Circular", "Radial audio visualization")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ArchWaveTheme {
                ArchWaveScreen()
            }
        }
    }
}

@Composable
fun ArchWaveScreen() {
    val context = androidx.compose.ui.platform.LocalContext.current

    val bass by AudioLevelState.bass.collectAsState()
    val mid by AudioLevelState.mid.collectAsState()
    val treble by AudioLevelState.treble.collectAsState()

    var selectedTab by remember { mutableStateOf("HOME") }
    var sensitivity by remember { mutableFloatStateOf(100f) }
    var animationEnabled by remember { mutableStateOf(true) }
    var lightTheme by remember { mutableStateOf(false) }
    var visualizerMode by remember { mutableStateOf(VisualizerMode.DOTS) }

    val themeTransition = tween<Color>(
        durationMillis = 650,
        easing = FastOutSlowInEasing
    )

    val background by animateColorAsState(
        targetValue = if (lightTheme) LightBackground else DarkBackground,
        animationSpec = themeTransition,
        label = "screen_background"
    )

    val card by animateColorAsState(
        targetValue = if (lightTheme) Color.White else Color(0xFF17191D),
        animationSpec = themeTransition,
        label = "surface_color"
    )

    val white by animateColorAsState(
        targetValue = if (lightTheme) Color(0xFF17191D) else Color(0xFFF2F3F5),
        animationSpec = themeTransition,
        label = "primary_text_color"
    )

    val gray by animateColorAsState(
        targetValue = if (lightTheme) Color(0xFF707580) else Color(0xFF92969E),
        animationSpec = themeTransition,
        label = "secondary_text_color"
    )

    var permissionGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    var captureActive by remember { mutableStateOf(false) }
    var captureMessage by remember { mutableStateOf("AUDIO CAPTURE NOT STARTED") }
    var searching by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("READY TO CONNECT") }

    val scope = rememberCoroutineScope()

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionGranted = granted
        captureMessage = if (granted) {
            "AUDIO PERMISSION GRANTED"
        } else {
            "AUDIO PERMISSION DENIED"
        }
    }

    val projectionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (
            result.resultCode == android.app.Activity.RESULT_OK &&
            result.data != null
        ) {
            val serviceIntent = Intent(
                context,
                AudioCaptureService::class.java
            ).apply {
                putExtra("resultCode", result.resultCode)
                putExtra("resultData", result.data)
            }

            try {
                ContextCompat.startForegroundService(context, serviceIntent)
                captureActive = true
                captureMessage = "AUDIO CAPTURE ACTIVE"
            } catch (e: Exception) {
                captureActive = false
                captureMessage = "SERVICE ERROR: ${e.javaClass.simpleName}"
            }
        } else {
            captureMessage = "SYSTEM CAPTURE PERMISSION DENIED"
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
        ) {
            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        "ARCHWAVE",
                        color = white,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 3.sp
                    )
                    Text(
                        "WIRELESS AUDIO",
                        color = gray,
                        fontSize = 9.sp,
                        letterSpacing = 2.sp
                    )
                }

                Spacer(Modifier.weight(1f))

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(card)
                        .padding(horizontal = 13.dp, vertical = 9.dp)
                ) {
                    Text("v1.0", color = gray, fontSize = 11.sp)
                }
            }

            Spacer(Modifier.height(16.dp))

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                // Переход между вкладками оставлен без изменений.
                Crossfade(
                    targetState = selectedTab,
                    label = "screen_transition"
                ) { tab ->
                    when (tab) {
                        "HOME" -> HomeScreen(
                            bass = bass,
                            mid = mid,
                            treble = treble,
                            sensitivity = sensitivity,
                            animationEnabled = animationEnabled,
                            visualizerMode = visualizerMode,
                            captureActive = captureActive,
                            captureMessage = captureMessage,
                            permissionGranted = permissionGranted,
                            searching = searching,
                            message = message,
                            white = white,
                            gray = gray,
                            card = card,
                            onCaptureClick = {
                                if (captureActive) {
                                    val stopIntent = Intent(
                                        context,
                                        AudioCaptureService::class.java
                                    ).apply {
                                        action = AudioCaptureService.ACTION_STOP
                                    }
                                    context.startService(stopIntent)
                                    captureActive = false
                                    captureMessage = "AUDIO CAPTURE STOPPED"
                                    AudioLevelState.reset()
                                } else if (!permissionGranted) {
                                    audioPermissionLauncher.launch(
                                        Manifest.permission.RECORD_AUDIO
                                    )
                                } else {
                                    val manager = context.getSystemService(
                                        Context.MEDIA_PROJECTION_SERVICE
                                    ) as MediaProjectionManager

                                    projectionLauncher.launch(
                                        manager.createScreenCaptureIntent()
                                    )
                                }
                            },
                            onSearchClick = {
                                searching = true
                                message = "SCANNING LOCAL NETWORK"
                                scope.launch {
                                    kotlinx.coroutines.delay(2000)
                                    searching = false
                                    message = "NO DESKTOP FOUND"
                                }
                            }
                        )

                        "SETTINGS" -> SettingsScreen(
                            sensitivity = sensitivity,
                            onSensitivityChange = { sensitivity = it },
                            animationEnabled = animationEnabled,
                            onAnimationChange = { animationEnabled = it },
                            lightTheme = lightTheme,
                            onThemeChange = { lightTheme = it },
                            visualizerMode = visualizerMode,
                            onVisualizerModeChange = { visualizerMode = it },
                            white = white,
                            gray = gray,
                            card = card
                        )

                        else -> DevicesScreen(
                            white = white,
                            gray = gray,
                            card = card
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            NavigationBar(
                selectedTab = selectedTab,
                onTabSelected = { selectedTab = it },
                card = card,
                white = white,
                gray = gray
            )

            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun NavigationBar(
    selectedTab: String,
    onTabSelected: (String) -> Unit,
    card: Color,
    white: Color,
    gray: Color
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = 8.dp,
                shape = RoundedCornerShape(22.dp),
                ambientColor = Accent.copy(alpha = 0.06f),
                spotColor = Accent.copy(alpha = 0.06f)
            )
            .clip(RoundedCornerShape(22.dp))
            .background(card)
            .padding(6.dp)
    ) {
        val itemWidth = (maxWidth - 8.dp) / 3
        val selectedIndex = when (selectedTab) {
            "HOME" -> 0
            "DEVICES" -> 1
            else -> 2
        }

        val indicatorOffset by animateDpAsState(
            targetValue = (itemWidth + 4.dp) * selectedIndex,
            animationSpec = spring(
                dampingRatio = 0.86f,
                stiffness = 350f
            ),
            label = "navigation_indicator"
        )

        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(itemWidth)
                .height(56.dp)
                .clip(RoundedCornerShape(17.dp))
                .background(Accent.copy(alpha = 0.13f))
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NavItem(
                "HOME", "⌂", selectedTab == "HOME",
                white, gray, Modifier.weight(1f)
            ) { onTabSelected("HOME") }

            NavItem(
                "DEVICES", "▣", selectedTab == "DEVICES",
                white, gray, Modifier.weight(1f)
            ) { onTabSelected("DEVICES") }

            NavItem(
                "SETTINGS", "⚙", selectedTab == "SETTINGS",
                white, gray, Modifier.weight(1f)
            ) { onTabSelected("SETTINGS") }
        }
    }
}

@Composable
fun HomeScreen(
    bass: Float,
    mid: Float,
    treble: Float,
    sensitivity: Float,
    animationEnabled: Boolean,
    visualizerMode: VisualizerMode,
    captureActive: Boolean,
    captureMessage: String,
    permissionGranted: Boolean,
    searching: Boolean,
    message: String,
    white: Color,
    gray: Color,
    card: Color,
    onCaptureClick: () -> Unit,
    onSearchClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            "Your sound.",
            color = white,
            fontSize = 35.sp,
            fontWeight = FontWeight.SemiBold
        )

        Text(
            "Your space.",
            color = gray,
            fontSize = 35.sp,
            fontWeight = FontWeight.SemiBold
        )

        Spacer(Modifier.height(8.dp))

        Text(
            "Bring your music to your desktop.",
            color = gray,
            fontSize = 14.sp
        )

        Spacer(Modifier.height(18.dp))

        // Основная область визуализатора.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(card)
                .padding(horizontal = 12.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            AudioWave(
                bass = bass,
                mid = mid,
                treble = treble,
                sensitivity = sensitivity,
                animationEnabled = animationEnabled,
                mode = visualizerMode
            )
        }

        Spacer(Modifier.height(8.dp))

        Text(
            visualizerMode.title.uppercase(),
            color = gray,
            fontSize = 9.sp,
            letterSpacing = 1.8.sp
        )

        Spacer(Modifier.height(16.dp))

        Text(
            "CONNECTION",
            color = gray,
            fontSize = 10.sp,
            letterSpacing = 2.sp
        )

        Spacer(Modifier.height(9.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(card)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(
                        if (searching) Accent else Color(0xFF656970)
                    )
            )

            Spacer(Modifier.width(13.dp))

            Column {
                Text(
                    if (searching) "Searching for desktop"
                    else "No desktop connected",
                    color = white,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )

                Spacer(Modifier.height(3.dp))
                Text(message, color = gray, fontSize = 10.sp)
            }
        }

        Spacer(Modifier.height(10.dp))

        Text(
            captureMessage,
            color = gray,
            fontSize = 10.sp,
            letterSpacing = 1.sp
        )

        Spacer(Modifier.height(15.dp))

        ActionButton(
            text = when {
                captureActive -> "STOP AUDIO CAPTURE"
                permissionGranted -> "START AUDIO CAPTURE"
                else -> "GRANT AUDIO PERMISSION"
            },
            background = if (captureActive) {
                Color(0xFF354A3B)
            } else {
                Color(0xFF252D40)
            },
            onClick = onCaptureClick
        )

        Spacer(Modifier.height(12.dp))

        ActionButton(
            text = if (searching) "SEARCHING..." else "CONNECT TO DESKTOP",
            background = Color(0xFFE8EAF0),
            textColor = Color(0xFF090A0C),
            enabled = !searching,
            onClick = onSearchClick
        )

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun ActionButton(
    text: String,
    background: Color,
    textColor: Color = Color.White,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .shadow(
                5.dp,
                RoundedCornerShape(19.dp),
                ambientColor = background.copy(alpha = 0.12f)
            )
            .clip(RoundedCornerShape(19.dp))
            .background(background)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = textColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.1.sp
        )
    }
}

@Composable
fun SettingsScreen(
    sensitivity: Float,
    onSensitivityChange: (Float) -> Unit,
    animationEnabled: Boolean,
    onAnimationChange: (Boolean) -> Unit,
    lightTheme: Boolean,
    onThemeChange: (Boolean) -> Unit,
    visualizerMode: VisualizerMode,
    onVisualizerModeChange: (VisualizerMode) -> Unit,
    white: Color,
    gray: Color,
    card: Color
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 16.dp)
    ) {
        Text(
            "Settings",
            color = white,
            fontSize = 32.sp,
            fontWeight = FontWeight.SemiBold
        )

        Text(
            "Customize your ArchWave experience.",
            color = gray,
            fontSize = 13.sp
        )

        Spacer(Modifier.height(24.dp))

        SettingsSectionTitle("VISUALIZER", gray)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(card)
                .padding(17.dp)
        ) {
            Text(
                "Visualization system",
                color = white,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )

            Spacer(Modifier.height(4.dp))

            Text(
                "Choose how your music is displayed.",
                color = gray,
                fontSize = 11.sp
            )

            Spacer(Modifier.height(14.dp))

            VisualizerMode.values().forEach { mode ->
                ModeOption(
                    mode = mode,
                    selected = visualizerMode == mode,
                    white = white,
                    gray = gray,
                    onClick = { onVisualizerModeChange(mode) }
                )

                if (mode != VisualizerMode.values().last()) {
                    Spacer(Modifier.height(7.dp))
                }
            }

            Spacer(Modifier.height(19.dp))
            Divider(color = gray.copy(alpha = 0.15f))
            Spacer(Modifier.height(16.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Sensitivity",
                        color = white,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )

                    Text(
                        "Adjust the reaction to music",
                        color = gray,
                        fontSize = 11.sp
                    )
                }

                Text(
                    "${sensitivity.toInt()}%",
                    color = Accent,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Slider(
                value = sensitivity,
                onValueChange = onSensitivityChange,
                valueRange = 0f..100f,
                colors = SliderDefaults.colors(
                    thumbColor = Accent,
                    activeTrackColor = Accent,
                    inactiveTrackColor = gray.copy(alpha = 0.3f)
                )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("0%", color = gray, fontSize = 10.sp)
                Text("100%", color = gray, fontSize = 10.sp)
            }
        }

        Spacer(Modifier.height(22.dp))

        SettingsSectionTitle("ANIMATION", gray)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(card)
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Visualizer animation",
                    color = white,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )

                Text(
                    "Enable animated movement",
                    color = gray,
                    fontSize = 11.sp
                )
            }

            Switch(
                checked = animationEnabled,
                onCheckedChange = onAnimationChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = Accent
                )
            )
        }

        Spacer(Modifier.height(22.dp))

        SettingsSectionTitle("APPEARANCE", gray)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(card)
                .padding(18.dp)
        ) {
            Text(
                "Application theme",
                color = white,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )

            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ThemeCard(
                    title = "DARK",
                    subtitle = "Midnight",
                    selected = !lightTheme,
                    preview = DarkBackground,
                    white = white,
                    modifier = Modifier.weight(1f)
                ) {
                    onThemeChange(false)
                }

                ThemeCard(
                    title = "LIGHT",
                    subtitle = "Daylight",
                    selected = lightTheme,
                    preview = LightBackground,
                    white = white,
                    modifier = Modifier.weight(1f)
                ) {
                    onThemeChange(true)
                }
            }
        }

        Spacer(Modifier.height(22.dp))

        SettingsSectionTitle("ABOUT", gray)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(card)
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    "ARCHWAVE",
                    color = white,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp
                )

                Text(
                    "Wireless Audio Visualizer",
                    color = gray,
                    fontSize = 11.sp
                )
            }

            Spacer(Modifier.weight(1f))

            Text(
                "VERSION 1.0",
                color = Accent,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun ModeOption(
    mode: VisualizerMode,
    selected: Boolean,
    white: Color,
    gray: Color,
    onClick: () -> Unit
) {
    val background by animateColorAsState(
        targetValue = if (selected) Accent.copy(alpha = 0.12f) else Color.Transparent,
        animationSpec = tween(220),
        label = "mode_background"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .background(background)
            .border(
                width = 1.dp,
                color = if (selected) Accent.copy(alpha = 0.65f)
                else gray.copy(alpha = 0.13f),
                shape = RoundedCornerShape(13.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                mode.title,
                color = white,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )

            Text(
                mode.description,
                color = gray,
                fontSize = 10.sp
            )
        }

        Box(
            modifier = Modifier
                .size(19.dp)
                .clip(CircleShape)
                .border(
                    1.5.dp,
                    if (selected) Accent else gray.copy(alpha = 0.5f),
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Box(
                    Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(Accent)
                )
            }
        }
    }
}

@Composable
fun ThemeCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    preview: Color,
    white: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val selectionColor by animateColorAsState(
        targetValue = if (selected) Accent.copy(alpha = 0.12f)
        else Color.Transparent,
        animationSpec = tween(260),
        label = "theme_selection"
    )

    val borderColor by animateColorAsState(
        targetValue = if (selected) Accent else white.copy(alpha = 0.12f),
        animationSpec = tween(260),
        label = "theme_border"
    )

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(selectionColor)
            .border(1.dp, borderColor, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(10.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(65.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(preview),
            contentAlignment = Alignment.Center
        ) {
            // Существующая смена символа сохранена.
            AnimatedContent(
                targetState = selected,
                transitionSpec = {
                    (fadeIn(tween(260)) + scaleIn(initialScale = 0.9f)) togetherWith
                            (fadeOut(tween(180)) + scaleOut(targetScale = 0.9f))
                },
                label = "theme_symbol"
            ) { isSelected ->
                Text(
                    text = when {
                        isSelected && title == "DARK" -> "☾"
                        isSelected && title == "LIGHT" -> "☀"
                        title == "DARK" -> "◐"
                        else -> "☼"
                    },
                    color = if (title == "DARK") Color.White
                    else Color(0xFF252D40),
                    fontSize = 23.sp
                )
            }
        }

        Spacer(Modifier.height(9.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    color = white,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )

                Text(
                    subtitle,
                    color = white.copy(alpha = 0.6f),
                    fontSize = 10.sp
                )
            }

            if (selected) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Accent),
                    contentAlignment = Alignment.Center
                ) {
                    Text("✓", color = Color.White, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
fun SettingsSectionTitle(title: String, gray: Color) {
    Text(
        title,
        color = gray,
        fontSize = 10.sp,
        letterSpacing = 2.sp,
        fontWeight = FontWeight.Bold
    )
    Spacer(Modifier.height(9.dp))
}

@Composable
fun DevicesScreen(
    white: Color,
    gray: Color,
    card: Color
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            "Devices",
            color = white,
            fontSize = 32.sp,
            fontWeight = FontWeight.SemiBold
        )

        Spacer(Modifier.height(8.dp))

        Text(
            "Your connected devices will appear here.",
            color = gray,
            fontSize = 13.sp
        )

        Spacer(Modifier.height(20.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(card)
                .padding(20.dp)
        ) {
            Column {
                Text(
                    "NO DEVICES CONNECTED",
                    color = white,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(Modifier.height(5.dp))

                Text(
                    "Connect your desktop to see it here.",
                    color = gray,
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
fun AudioWave(
    bass: Float,
    mid: Float,
    treble: Float,
    sensitivity: Float,
    animationEnabled: Boolean,
    mode: VisualizerMode
) {
    val animatedBass by animateFloatAsState(
        targetValue = if (animationEnabled) bass else 0f,
        animationSpec = spring(
            dampingRatio = 0.82f,
            stiffness = 240f
        ),
        label = "bass_level"
    )

    val animatedMid by animateFloatAsState(
        targetValue = if (animationEnabled) mid else 0f,
        animationSpec = spring(
            dampingRatio = 0.82f,
            stiffness = 240f
        ),
        label = "mid_level"
    )

    val animatedTreble by animateFloatAsState(
        targetValue = if (animationEnabled) treble else 0f,
        animationSpec = spring(
            dampingRatio = 0.82f,
            stiffness = 240f
        ),
        label = "treble_level"
    )

    val phaseAnimation = rememberInfiniteTransition(label = "visualizer_motion")

    val animatedPhase by phaseAnimation.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = 3200,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "visualizer_phase"
    )

    val phase = if (animationEnabled) animatedPhase else 0f

    Canvas(
        modifier = Modifier.fillMaxSize()
    ) {
        val width = size.width
        val height = size.height
        val centerY = height / 2f
        val centerX = width / 2f
        val factor = (sensitivity / 100f) * 1.8f

        val b = (animatedBass * factor).coerceIn(0f, 1.5f)
        val m = (animatedMid * factor).coerceIn(0f, 1.5f)
        val t = (animatedTreble * factor).coerceIn(0f, 1.5f)

        when (mode) {
            VisualizerMode.DOTS -> {
                val columns = 27
                val rows = 9
                val spacingX = width / (columns + 1)
                val spacingY = height / (rows + 1)
                val maxRadius = 2.6f

                for (xIndex in 0 until columns) {
                    val xPosition = xIndex.toFloat() / (columns - 1)
                    val band = when {
                        xPosition < 0.33f -> b
                        xPosition < 0.66f -> m
                        else -> t
                    }

                    for (yIndex in 0 until rows) {
                        val yPosition = yIndex.toFloat() / (rows - 1)
                        val distance = abs(yPosition - 0.5f) * 2f

                        val envelope = (1f - distance).coerceAtLeast(0f)
                        val movement = if (animationEnabled) {
                            (sin(xIndex * 0.42f + phase) * 0.5f + 0.5f)
                        } else {
                            0.25f
                        }

                        val response = (band * envelope * movement).coerceIn(0f, 1f)
                        val radius = maxRadius + response * 3.2f
                        val alpha = 0.22f + response * 0.78f

                        drawCircle(
                            color = if (response > 0.55f) Accent.copy(alpha = alpha)
                            else VisualizerWhite.copy(alpha = alpha),
                            radius = radius,
                            center = Offset(
                                spacingX * (xIndex + 1),
                                spacingY * (yIndex + 1)
                            )
                        )
                    }
                }
            }

            VisualizerMode.WAVE -> {
                val path = Path()
                val points = 100

                for (i in 0..points) {
                    val x = width * i / points
                    val position = i.toFloat() / points

                    val band = when {
                        position < 0.33f -> b
                        position < 0.66f -> m
                        else -> t
                    }

                    val envelope = sin(position * PI).toFloat()
                    val movement = if (animationEnabled) {
                        sin(position * 12f * PI.toFloat() + phase)
                    } else {
                        0f
                    }

                    val audioWave = sin(position * 7f * PI.toFloat() + phase * 0.35f)
                    val displacement = (
                            movement * 5f +
                                    audioWave * band * 42f
                            ) * envelope

                    val y = centerY + displacement

                    if (i == 0) path.moveTo(x, y)
                    else path.lineTo(x, y)
                }

                drawPath(
                    path = path,
                    color = Accent.copy(alpha = 0.13f),
                    style = Stroke(width = 10f, cap = StrokeCap.Round)
                )

                drawPath(
                    path = path,
                    color = VisualizerWhite,
                    style = Stroke(width = 2.5f, cap = StrokeCap.Round)
                )
            }

            VisualizerMode.SPECTRUM -> {
                val bars = 36
                val gap = 4f
                val barWidth = (width - gap * (bars - 1)) / bars

                for (i in 0 until bars) {
                    val position = i.toFloat() / (bars - 1)

                    val band = when {
                        position < 0.33f -> b
                        position < 0.66f -> m
                        else -> t
                    }

                    val shape = sin(position * PI).toFloat()
                    val movement = if (animationEnabled) {
                        (sin(i * 0.48f + phase) + 1f) * 0.5f
                    } else {
                        0.15f
                    }

                    val level = (
                            5f + shape * (8f + band * 75f) * (0.35f + movement * 0.65f)
                            ).coerceIn(5f, height * 0.47f)

                    val x = i * (barWidth + gap)

                    drawRoundRect(
                        color = Accent.copy(alpha = 0.12f),
                        topLeft = Offset(x, centerY - level - 3f),
                        size = androidx.compose.ui.geometry.Size(
                            barWidth,
                            level * 2f + 6f
                        ),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(5f)
                    )

                    drawRoundRect(
                        color = VisualizerWhite.copy(
                            alpha = 0.65f + band.coerceIn(0f, 0.35f)
                        ),
                        topLeft = Offset(x, centerY - level),
                        size = androidx.compose.ui.geometry.Size(
                            barWidth,
                            level * 2f
                        ),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f)
                    )
                }
            }

            VisualizerMode.CIRCULAR -> {
                val radius = minOf(width, height) * 0.22f
                val rays = 64

                drawCircle(
                    color = Accent.copy(alpha = 0.12f),
                    radius = radius,
                    center = Offset(centerX, centerY),
                    style = Stroke(width = 1.5f)
                )

                drawCircle(
                    color = VisualizerWhite.copy(alpha = 0.08f),
                    radius = radius * 0.68f,
                    center = Offset(centerX, centerY),
                    style = Stroke(width = 1f)
                )

                for (i in 0 until rays) {
                    val angle = (i.toFloat() / rays * 2f * PI).toFloat()
                    val position = i.toFloat() / rays

                    val band = when {
                        position < 0.33f -> b
                        position < 0.66f -> m
                        else -> t
                    }

                    val movement = if (animationEnabled) {
                        (sin(angle * 4f + phase) + 1f) * 0.5f
                    } else {
                        0.1f
                    }

                    val length = 3f + band * 23f * (0.35f + movement * 0.65f)

                    val start = Offset(
                        centerX + cos(angle) * radius,
                        centerY + sin(angle) * radius
                    )

                    val end = Offset(
                        centerX + cos(angle) * (radius + length),
                        centerY + sin(angle) * (radius + length)
                    )

                    drawLine(
                        color = if (band > 0.5f) Accent
                        else VisualizerWhite,
                        start = start,
                        end = end,
                        strokeWidth = 2f,
                        cap = StrokeCap.Round
                    )
                }

                drawCircle(
                    color = VisualizerWhite,
                    radius = 3f,
                    center = Offset(centerX, centerY)
                )
            }
        }
    }
}

@Composable
fun NavItem(
    label: String,
    icon: String,
    selected: Boolean,
    white: Color,
    gray: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(17.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp, horizontal = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            icon,
            color = if (selected) Accent else gray,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.height(3.dp))

        Text(
            label,
            color = if (selected) white else gray,
            fontSize = 9.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            letterSpacing = 1.sp
        )
    }
}
