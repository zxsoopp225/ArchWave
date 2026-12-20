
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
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
    val level by AudioLevelState.level.collectAsState()

    var selectedTab by remember { mutableStateOf("HOME") }
    var sensitivity by remember { mutableFloatStateOf(100f) }
    var animationEnabled by remember { mutableStateOf(true) }
    var lightTheme by remember { mutableStateOf(false) }
    var visualizerMode by remember {
        mutableStateOf(VisualizerMode.DOTS)
    }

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
    var captureMessage by remember {
        mutableStateOf("AUDIO CAPTURE NOT STARTED")
    }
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
                ContextCompat.startForegroundService(
                    context,
                    serviceIntent
                )
                captureActive = true
                captureMessage = "AUDIO CAPTURE ACTIVE"
            } catch (e: Exception) {
                captureActive = false
                captureMessage =
                    "SERVICE ERROR: ${e.javaClass.simpleName}"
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
                        .padding(
                            horizontal = 13.dp,
                            vertical = 9.dp
                        )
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
                Crossfade(
                    targetState = selectedTab,
                    label = "screen_transition"
                ) { tab ->
                    when (tab) {
                        "HOME" -> HomeScreen(
                            bass = bass,
                            mid = mid,
                            treble = treble,
                            level = level,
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
                                        action =
                                            AudioCaptureService.ACTION_STOP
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
                            onSensitivityChange = {
                                sensitivity = it
                            },
                            animationEnabled = animationEnabled,
                            onAnimationChange = {
                                animationEnabled = it
                            },
                            lightTheme = lightTheme,
                            onThemeChange = {
                                lightTheme = it
                            },
                            visualizerMode = visualizerMode,
                            onVisualizerModeChange = {
                                visualizerMode = it
                            },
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
            .padding(start = 6.dp, top = 6.dp, end = 6.dp, bottom = 9.dp)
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
                .offset(x = indicatorOffset, y = 1.dp)
                .width(itemWidth)
                .height(54.dp)
                .clip(RoundedCornerShape(17.dp))
                .background(Accent.copy(alpha = 0.13f))
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NavItem(
                "HOME",
                NavIcon.HOME,
                selectedTab == "HOME",
                white,
                gray,
                Modifier.weight(1f)
            ) {
                onTabSelected("HOME")
            }

            NavItem(
                "DEVICES",
                NavIcon.DEVICES,
                selectedTab == "DEVICES",
                white,
                gray,
                Modifier.weight(1f)
            ) {
                onTabSelected("DEVICES")
            }

            NavItem(
                "SETTINGS",
                NavIcon.SETTINGS,
                selectedTab == "SETTINGS",
                white,
                gray,
                Modifier.weight(1f)
            ) {
                onTabSelected("SETTINGS")
            }
        }
    }
}

@Composable
fun HomeScreen(
    bass: Float,
    mid: Float,
    treble: Float,
    level: Float,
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

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(card)
                .padding(
                    horizontal = 12.dp,
                    vertical = 14.dp
                ),
            contentAlignment = Alignment.Center
        ) {
            val visualizerAlpha by animateFloatAsState(
                targetValue = if (captureActive) 1f else 0f,
                animationSpec = tween(durationMillis = 450),
                label = "visualizerAlpha"
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(visualizerAlpha)
            ) {
                AudioWave(
                    bass = bass,
                    mid = mid,
                    treble = treble,
                    level = level,
                    sensitivity = sensitivity,
                    animationEnabled = animationEnabled,
                    mode = visualizerMode
                )
            }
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
                        if (searching) Accent
                        else Color(0xFF656970)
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

                Text(
                    message,
                    color = gray,
                    fontSize = 10.sp
                )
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
            text = if (searching) "SEARCHING..."
            else "CONNECT TO DESKTOP",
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
            .clickable(
                enabled = enabled,
                onClick = onClick
            ),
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
                .padding(15.dp)
        ) {
            Text(
                "Visualization system",
                color = white,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )

            Spacer(Modifier.height(3.dp))

            Text(
                "Choose how your music is displayed.",
                color = gray,
                fontSize = 10.sp
            )

            Spacer(Modifier.height(12.dp))

            VisualizerMode.values().toList().chunked(2).forEach { rowModes ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowModes.forEach { mode ->
                        ModeOption(
                            mode = mode,
                            selected = visualizerMode == mode,
                            white = white,
                            gray = gray,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                onVisualizerModeChange(mode)
                            }
                        )
                    }

                    if (rowModes.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }

                Spacer(Modifier.height(7.dp))
            }

            Spacer(Modifier.height(8.dp))

            HorizontalDivider(
                color = gray.copy(alpha = 0.15f)
            )

            Spacer(Modifier.height(13.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Sensitivity",
                        color = white,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )

                    Text(
                        "Adjust the reaction to music",
                        color = gray,
                        fontSize = 10.sp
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
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val background by animateColorAsState(
        targetValue = if (selected) {
            Accent.copy(alpha = 0.13f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(200),
        label = "mode_background"
    )

    val borderColor by animateColorAsState(
        targetValue = if (selected) {
            Accent.copy(alpha = 0.75f)
        } else {
            gray.copy(alpha = 0.16f)
        },
        animationSpec = tween(200),
        label = "mode_border"
    )

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(background)
            .border(
                1.dp,
                borderColor,
                RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(
                horizontal = 9.dp,
                vertical = 9.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                mode.title,
                color = white,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )

            Text(
                when (mode) {
                    VisualizerMode.DOTS -> "Nothing matrix"
                    VisualizerMode.WAVE -> "Smooth signal"
                    VisualizerMode.SPECTRUM -> "Frequency bars"
                    VisualizerMode.CIRCULAR -> "Radial pulse"
                },
                color = gray,
                fontSize = 8.sp,
                maxLines = 1
            )
        }

        Box(
            modifier = Modifier
                .size(15.dp)
                .clip(CircleShape)
                .border(
                    1.2.dp,
                    if (selected) Accent else gray.copy(alpha = 0.5f),
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Box(
                    Modifier
                        .size(7.dp)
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
        targetValue = if (selected) {
            Accent.copy(alpha = 0.12f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(260),
        label = "theme_selection"
    )

    val borderColor by animateColorAsState(
        targetValue = if (selected) Accent
        else white.copy(alpha = 0.12f),
        animationSpec = tween(260),
        label = "theme_border"
    )

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(selectionColor)
            .border(
                1.dp,
                borderColor,
                RoundedCornerShape(16.dp)
            )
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
            // Существующая анимация смены символа сохранена.
            AnimatedContent(
                targetState = selected,
                transitionSpec = {
                    (fadeIn(tween(260)) +
                            scaleIn(initialScale = 0.9f)) togetherWith
                            (fadeOut(tween(180)) +
                                    scaleOut(targetScale = 0.9f))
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
                    color = if (title == "DARK") {
                        Color.White
                    } else {
                        Color(0xFF252D40)
                    },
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
                    Text(
                        "✓",
                        color = Color.White,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

@Composable
fun SettingsSectionTitle(
    title: String,
    gray: Color
) {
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
    level: Float,
    sensitivity: Float,
    animationEnabled: Boolean,
    mode: VisualizerMode
) {
    val spectrum by AudioLevelState.spectrum.collectAsState()
    val factor = (sensitivity / 100f * 1.65f).coerceIn(0f, 2f)
    val scaledBass = (bass * factor).coerceIn(0f, 1f)

    val values = remember(spectrum, animationEnabled, factor) {
        FloatArray(AudioLevelState.BAND_COUNT) { i ->
            if (animationEnabled) {
                (spectrum.getOrElse(i) { 0f } * factor).coerceIn(0f, 1f)
            } else 0f
        }
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val cy = h * 0.5f
        val count = values.size

        fun bandAt(position: Float): Float {
            val centeredPosition = kotlin.math.abs(position.coerceIn(0f, 1f) * 2f - 1f)
            val index = centeredPosition * (count - 1)
            val low = index.toInt()
            val high = minOf(low + 1, count - 1)
            val fraction = index - low
            return values[low] * (1f - fraction) + values[high] * fraction
        }

        when (mode) {
            VisualizerMode.DOTS -> {
                val columns = 35
                val rows = 11
                val gapX = w / (columns + 1)
                val gapY = h / (rows + 1)

                for (column in 0 until columns) {
                    val x = (column + 1) * gapX
                    val position = column.toFloat() / (columns - 1)
                    val energy = bandAt(position)
                    val lit = (energy * rows * 1.65f).toInt().coerceIn(0, rows)

                    for (row in 0 until rows) {
                        val fromBottom = rows - row
                        val active = fromBottom <= lit
                        val radius = if (active) 2.55f + energy * 1.25f else 1.45f
                        val alpha = if (active) 0.42f + energy * 0.55f else 0.075f

                        drawCircle(
                            color = if (active && column % 7 == 0)
                                Accent.copy(alpha = alpha)
                            else VisualizerWhite.copy(alpha = alpha),
                            radius = radius,
                            center = Offset(x, (row + 1) * gapY)
                        )
                    }
                }
            }

            VisualizerMode.WAVE -> {
                val path = Path()
                val points = 96

                for (i in 0..points) {
                    val xPosition = i.toFloat() / points
                    val energy = bandAt(xPosition)
                    val y = cy - energy * h * 0.43f

                    if (i == 0) path.moveTo(xPosition * w, y)
                    else path.lineTo(xPosition * w, y)
                }

                val lower = Path()
                for (i in 0..points) {
                    val xPosition = i.toFloat() / points
                    val energy = bandAt(xPosition)
                    val y = cy + energy * h * 0.43f

                    if (i == 0) lower.moveTo(xPosition * w, y)
                    else lower.lineTo(xPosition * w, y)
                }

                drawPath(
                    path,
                    Accent.copy(alpha = 0.12f),
                    style = Stroke(width = 8f, cap = StrokeCap.Round)
                )
                drawPath(
                    path,
                    Accent.copy(alpha = 0.92f),
                    style = Stroke(width = 2.2f, cap = StrokeCap.Round)
                )
                drawPath(
                    lower,
                    VisualizerWhite.copy(alpha = 0.72f),
                    style = Stroke(width = 1.5f, cap = StrokeCap.Round)
                )
            }

            VisualizerMode.SPECTRUM -> {
                val bars = 48
                val gap = 3f
                val barWidth = (w - gap * (bars - 1)) / bars

                for (i in 0 until bars) {
                    val energy = if (i % 2 == 0) {
                        scaledBass
                    } else {
                        bandAt(i.toFloat() / (bars - 1))
                    }
                    val barHeight = energy * h * 0.82f
                    if (barHeight < 0.8f) continue

                    val x = i * (barWidth + gap)
                    val color = if (i % 8 == 0) Accent else VisualizerWhite

                    drawRoundRect(
                        color = color.copy(alpha = 0.12f),
                        topLeft = Offset(x - 1f, cy - barHeight * 0.5f - 2f),
                        size = androidx.compose.ui.geometry.Size(
                            barWidth + 2f, barHeight + 4f
                        ),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f)
                    )

                    drawRoundRect(
                        color = color.copy(alpha = 0.88f),
                        topLeft = Offset(x, cy - barHeight * 0.5f),
                        size = androidx.compose.ui.geometry.Size(
                            barWidth, barHeight
                        ),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(3f)
                    )
                }
            }

            VisualizerMode.CIRCULAR -> {
                val radius = minOf(w, h) * 0.235f
                val rays = 72

                drawCircle(
                    color = VisualizerWhite.copy(alpha = 0.12f),
                    radius = radius,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1f)
                )

                drawCircle(
                    color = Accent.copy(alpha = 0.08f),
                    radius = radius * 0.72f,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1f)
                )

                for (i in 0 until rays) {
                    val position = i.toFloat() / rays
                    val energy = if (i % 2 == 0) {
                        scaledBass
                    } else {
                        bandAt(position)
                    }
                    val angle = position * 2f * PI.toFloat() - PI.toFloat() / 2f
                    val length = energy * minOf(w, h) * 0.19f

                    if (length < 0.8f) continue

                    val start = Offset(
                        cx + kotlin.math.cos(angle) * radius,
                        cy + kotlin.math.sin(angle) * radius
                    )
                    val end = Offset(
                        cx + kotlin.math.cos(angle) * (radius + length),
                        cy + kotlin.math.sin(angle) * (radius + length)
                    )

                    val color = if (i % 9 == 0) Accent else VisualizerWhite

                    drawLine(
                        color = color.copy(alpha = 0.45f + energy * 0.5f),
                        start = start,
                        end = end,
                        strokeWidth = if (i % 3 == 0) 2.5f else 1.7f,
                        cap = StrokeCap.Round
                    )
                }

                drawCircle(
                    color = Accent.copy(alpha = 0.12f + scaledBass * 0.48f),
                    radius = 7f + scaledBass * 20f,
                    center = Offset(cx, cy),
                    style = Stroke(width = 2.5f)
                )

                drawCircle(
                    color = VisualizerWhite.copy(alpha = 0.85f),
                    radius = 2.5f,
                    center = Offset(cx, cy)
                )
            }
        }
    }
}

enum class NavIcon {
    HOME, DEVICES, SETTINGS
}

@Composable
fun NavItem(
    label: String,
    icon: NavIcon,
    selected: Boolean,
    white: Color,
    gray: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.2f else 1f,
        animationSpec = spring(
            dampingRatio = 0.58f,
            stiffness = 300f
        ),
        label = "nav_scale"
    )

    val glow by animateFloatAsState(
        targetValue = if (selected) 0.20f else 0f,
        animationSpec = tween(320),
        label = "nav_glow"
    )

    val lift by animateFloatAsState(
        targetValue = if (selected) 1.8f else 0f,
        animationSpec = spring(
            dampingRatio = 0.55f,
            stiffness = 260f
        ),
        label = "nav_lift"
    )

    val rotation by animateFloatAsState(
        targetValue = if (selected && icon == NavIcon.SETTINGS) 90f else 0f,
        animationSpec = spring(
            dampingRatio = 0.7f,
            stiffness = 180f
        ),
        label = "nav_rotation"
    )

    val spread by animateFloatAsState(
        targetValue = if (selected && icon == NavIcon.DEVICES) 1.5f else 0f,
        animationSpec = spring(
            dampingRatio = 0.65f,
            stiffness = 240f
        ),
        label = "nav_devices"
    )

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(17.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp, horizontal = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Canvas(Modifier.size(27.dp)) {
            val sx = size.width / 24f
            val sy = size.height / 24f
            val color = if (selected) Accent else gray
            val stroke = 1.7f
            val center = this.center

            if (glow > 0f) {
                drawCircle(
                    color = Accent.copy(alpha = glow),
                    radius = 11f * sx,
                    center = center
                )
            }

            withTransform({
                rotate(rotation, pivot = center)
                scale(iconScale, iconScale, pivot = center)
                translate(top = -lift * sy)
            }) {
                fun point(x: Float, y: Float) =
                    Offset(x * sx, y * sy)

                when (icon) {
                    NavIcon.HOME -> {
                        val path = Path().apply {
                            moveTo(3f * sx, 10f * sy)
                            lineTo(12f * sx, 3f * sy)
                            lineTo(21f * sx, 10f * sy)
                            lineTo(21f * sx, 21f * sy)
                            lineTo(14.5f * sx, 21f * sy)
                            lineTo(14.5f * sx, 14f * sy)
                            lineTo(9.5f * sx, 14f * sy)
                            lineTo(9.5f * sx, 21f * sy)
                            lineTo(3f * sx, 21f * sy)
                            close()
                        }
                        drawPath(
                            path = path,
                            color = color,
                            style = Stroke(
                                width = stroke * sx,
                                cap = StrokeCap.Round
                            )
                        )
                    }

                    NavIcon.DEVICES -> {
                        drawRoundRect(
                            color = color,
                            topLeft = point(3f - spread, 4f),
                            size = androidx.compose.ui.geometry.Size(
                                11f * sx, 16f * sy
                            ),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(2f * sx),
                            style = Stroke(width = stroke * sx)
                        )
                        drawLine(
                            color,
                            point(6.5f - spread, 17f),
                            point(10.5f - spread, 17f),
                            stroke * sx
                        )
                        drawRoundRect(
                            color = color,
                            topLeft = point(15f + spread, 8f),
                            size = androidx.compose.ui.geometry.Size(
                                7f * sx, 12f * sy
                            ),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.5f * sx),
                            style = Stroke(width = stroke * sx)
                        )
                        drawLine(
                            color,
                            point(17f + spread, 17f),
                            point(20f + spread, 17f),
                            stroke * sx
                        )
                    }

                    NavIcon.SETTINGS -> {
                        drawCircle(
                            color = color,
                            radius = 8f * sx,
                            style = Stroke(width = stroke * sx)
                        )
                        drawCircle(
                            color = color,
                            radius = 3f * sx,
                            style = Stroke(width = stroke * sx)
                        )
                        for (i in 0 until 8) {
                            val angle = i * (PI.toFloat() / 4f)
                            drawLine(
                                color = color,
                                start = point(
                                    12f + cos(angle) * 9f,
                                    12f + sin(angle) * 9f
                                ),
                                end = point(
                                    12f + cos(angle) * 11f,
                                    12f + sin(angle) * 11f
                                ),
                                strokeWidth = stroke * sx,
                                cap = StrokeCap.Round
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(3.dp))

        Text(
            label,
            color = if (selected) white else gray,
            fontSize = 9.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            letterSpacing = if (selected) 1.2.sp else 1.sp
        )
    }
}

