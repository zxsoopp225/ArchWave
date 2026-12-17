
package com.archwave.app

import android.os.Bundle
import android.content.Context
import android.content.Intent
import android.Manifest
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.archwave.app.audio.AudioCaptureService
import com.archwave.app.ui.theme.ArchWaveTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sin

private val Accent = Color(0xFF8FA8FF)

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

    val themeTransition = tween<Color>(
        durationMillis = 650,
        easing = FastOutSlowInEasing
    )

    val background by animateColorAsState(
        targetValue = if (lightTheme) Color(0xFFF0F1F6) else Color(0xFF090A0C),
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
                        .clip(RoundedCornerShape(50))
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
                                    delay(2000)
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

            // ПЛАВНО ДВИГАЮЩИЙСЯ ИНДИКАТОР НАВИГАЦИИ
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(
                        elevation = 12.dp,
                        shape = RoundedCornerShape(22.dp),
                        ambientColor = Accent.copy(alpha = 0.08f),
                        spotColor = Accent.copy(alpha = 0.08f)
                    )
                    .clip(RoundedCornerShape(22.dp))
                    .background(card)
                    .padding(6.dp)
            ) {
                val navItemWidth = (maxWidth - 8.dp) / 3

                val selectedIndex = when (selectedTab) {
                    "HOME" -> 0
                    "DEVICES" -> 1
                    else -> 2
                }

                val indicatorOffset by animateDpAsState(
                    targetValue = (navItemWidth + 4.dp) * selectedIndex,
                    animationSpec = spring(
                        dampingRatio = 0.82f,
                        stiffness = 420f
                    ),
                    label = "navigation_indicator"
                )

                Box(
                    modifier = Modifier
                        .offset(x = indicatorOffset)
                        .width(navItemWidth)
                        .height(56.dp)
                        .clip(RoundedCornerShape(17.dp))
                        .background(Accent.copy(alpha = 0.16f))
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    NavItem(
                        label = "HOME",
                        icon = "⌂",
                        selected = selectedTab == "HOME",
                        white = white,
                        gray = gray,
                        modifier = Modifier.weight(1f)
                    ) {
                        selectedTab = "HOME"
                    }

                    NavItem(
                        label = "DEVICES",
                        icon = "▣",
                        selected = selectedTab == "DEVICES",
                        white = white,
                        gray = gray,
                        modifier = Modifier.weight(1f)
                    ) {
                        selectedTab = "DEVICES"
                    }

                    NavItem(
                        label = "SETTINGS",
                        icon = "⚙",
                        selected = selectedTab == "SETTINGS",
                        white = white,
                        gray = gray,
                        modifier = Modifier.weight(1f)
                    ) {
                        selectedTab = "SETTINGS"
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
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

        Spacer(Modifier.height(20.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(155.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(card),
            contentAlignment = Alignment.Center
        ) {
            AudioWave(
                bass = bass,
                mid = mid,
                treble = treble,
                sensitivity = sensitivity,
                animationEnabled = animationEnabled
            )
        }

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
                    .size(10.dp)
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (searching) Color(0xFFD6D6D6)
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

        Spacer(Modifier.height(17.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .shadow(
                    10.dp,
                    RoundedCornerShape(20.dp),
                    ambientColor = Accent.copy(alpha = 0.18f),
                    spotColor = Accent.copy(alpha = 0.18f)
                )
                .clip(RoundedCornerShape(20.dp))
                .background(
                    if (captureActive) Color(0xFF354A3B)
                    else Color(0xFF252D40)
                )
                .clickable { onCaptureClick() },
            contentAlignment = Alignment.Center
        ) {
            Text(
                when {
                    captureActive -> "STOP AUDIO CAPTURE"
                    permissionGranted -> "START AUDIO CAPTURE"
                    else -> "GRANT AUDIO PERMISSION"
                },
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.3.sp
            )
        }

        Spacer(Modifier.height(16.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .shadow(7.dp, RoundedCornerShape(20.dp))
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFFE8EAF0))
                .clickable(enabled = !searching) {
                    onSearchClick()
                },
            contentAlignment = Alignment.Center
        ) {
            Text(
                if (searching) "SEARCHING..." else "CONNECT TO DESKTOP",
                color = Color(0xFF090A0C),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.3.sp
            )
        }

        Spacer(Modifier.height(12.dp))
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

        Spacer(Modifier.height(25.dp))

        SettingsSectionTitle("VISUALIZER", gray)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(card)
                .padding(18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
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
                steps = 99,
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
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Background animation",
                    color = white,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )

                Text(
                    "Animate the visualizer waves",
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
                    preview = Color(0xFF090A0C),
                    white = white,
                    modifier = Modifier.weight(1f)
                ) {
                    onThemeChange(false)
                }

                ThemeCard(
                    title = "LIGHT",
                    subtitle = "Daylight",
                    selected = lightTheme,
                    preview = Color(0xFFF0F1F6),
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
        targetValue = if (selected) Accent.copy(alpha = 0.13f) else Color.Transparent,
        animationSpec = tween(350, easing = FastOutSlowInEasing),
        label = "theme_selection"
    )

    val borderColor by animateColorAsState(
        targetValue = if (selected) Accent else white.copy(alpha = 0.12f),
        animationSpec = tween(350, easing = FastOutSlowInEasing),
        label = "theme_border"
    )

    val borderWidth by animateDpAsState(
        targetValue = if (selected) 1.7.dp else 1.dp,
        animationSpec = tween(350, easing = FastOutSlowInEasing),
        label = "theme_border_width"
    )

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(selectionColor)
            .border(
                borderWidth,
                borderColor,
                RoundedCornerShape(16.dp)
            )
            .clickable { onClick() }
            .padding(10.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(70.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(preview)
                .border(
                    1.dp,
                    white.copy(alpha = 0.1f),
                    RoundedCornerShape(10.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AnimatedContent(
                    targetState = selected,
                    transitionSpec = {
                        (fadeIn(tween(260)) + scaleIn(initialScale = 0.72f)) togetherWith
                                (fadeOut(tween(180)) + scaleOut(targetScale = 0.82f))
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
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Box(
                    Modifier
                        .width(44.dp)
                        .height(5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (title == "DARK") Color.White.copy(alpha = 0.85f)
                            else Color(0xFF252D40).copy(alpha = 0.75f)
                        )
                )

                Box(
                    Modifier
                        .width(28.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Accent)
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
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

            Crossfade(
                targetState = selected,
                animationSpec = tween(250),
                label = "theme_indicator"
            ) { isSelected ->
                if (isSelected) {
                    Box(
                        modifier = Modifier
                            .size(21.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Accent),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "✓",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    Box(
                        Modifier.size(21.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            if (title == "DARK") "☾" else "☀",
                            color = white.copy(alpha = 0.55f),
                            fontSize = 15.sp
                        )
                    }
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
    sensitivity: Float,
    animationEnabled: Boolean
) {
    val animatedBass by animateFloatAsState(
        targetValue = if (animationEnabled) bass else 0f,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = 180f
        ),
        label = "bass"
    )

    val animatedMid by animateFloatAsState(
        targetValue = if (animationEnabled) mid else 0f,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = 180f
        ),
        label = "mid"
    )

    val animatedTreble by animateFloatAsState(
        targetValue = if (animationEnabled) treble else 0f,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = 180f
        ),
        label = "treble"
    )

    val phase = remember { Animatable(0f) }

    LaunchedEffect(animationEnabled) {
        if (animationEnabled) {
            while (true) {
                phase.animateTo(
                    targetValue = (2 * Math.PI).toFloat(),
                    animationSpec = tween(
                        durationMillis = 2400,
                        easing = LinearEasing
                    )
                )

                phase.snapTo(0f)
            }
        } else {
            phase.animateTo(
                targetValue = 0f,
                animationSpec = tween(
                    durationMillis = 420,
                    easing = FastOutSlowInEasing
                )
            )
        }
    }

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(125.dp)
            .padding(horizontal = 18.dp)
    ) {
        val count = 55
        val gap = size.width / count
        val center = size.height / 2
        val sensitivityFactor = sensitivity / 100f

        for (i in 0 until count) {
            val position = i.toFloat() / (count - 1)

            val envelope = sin(
                position * Math.PI
            ).toFloat().coerceAtLeast(0f)

            val level = when {
                position < 0.33f -> animatedBass
                position < 0.66f -> animatedMid
                else -> animatedTreble
            }

            val wave1 = if (animationEnabled) {
                sin(i * 0.32f + phase.value)
            } else {
                sin(i * 0.32f)
            }

            val wave2 = if (animationEnabled) {
                sin(i * 0.16f - phase.value * 1.4f)
            } else {
                sin(i * 0.16f)
            }

            val combinedWave = abs(
                wave1 * 0.65f + wave2 * 0.35f
            )

            val height = (
                    2.5f + envelope * combinedWave *
                            (10f + level * sensitivityFactor * 105f)
                    ).coerceAtLeast(2f)

            val x = i * gap + gap / 2
            val stroke = (2.2f + level * 1.2f).dp.toPx()

            drawLine(
                color = Accent.copy(alpha = 0.12f),
                start = Offset(x, center - height * 1.5f),
                end = Offset(x, center + height * 1.5f),
                strokeWidth = stroke * 3f,
                cap = StrokeCap.Round
            )

            drawLine(
                color = Color(0xFFE8EAF0),
                start = Offset(x, center - height),
                end = Offset(x, center + height),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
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
            .background(Color.Transparent)
            .clickable { onClick() }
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
            fontWeight = if (selected) FontWeight.Bold
            else FontWeight.Medium,
            letterSpacing = 1.sp
        )
    }
}
