package com.example.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.ui.auth.attemptAutoSignIn
import com.example.ui.auth.onGoogleSignInClicked
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

private val ObsidianBlack = Color(0xFF09090B)
private val NeonLime = Color(0xFFA3E635)
private val AuthPrimaryGreen = Color(0xFFB8F35B)
private val MutedText = Color(0xFF9EA6B5)
private val SubtleText = Color(0xFF717A8A)

private enum class GamingTileIcon {
    CONTROLLER,
    HEADPHONES,
    TROPHY,
    DPAD,
    SYMBOL_TRIANGLE,
    SYMBOL_CIRCLE,
    SYMBOL_CROSS,
    SYMBOL_SQUARE
}

@Immutable
private data class FloatingTileSpec(
    val icon: GamingTileIcon,
    val xFraction: Float,
    val yFraction: Float,
    val tileSize: Dp,
    val iconSize: Dp,
    val baseRotationDeg: Float,
    val tiltRangeDeg: Float,
    val bobAmplitudeDp: Float,
    val phaseOffsetRad: Float,
    val depthAlpha: Float,
    val isHero: Boolean = false,
    val useLimeIcon: Boolean = false
)

// 8 glassmorphic tiles floating at staggered depths in the upper-middle area
private val FloatingGamingTiles = listOf(
    // Far depth layer (subtle translucent accents)
    FloatingTileSpec(
        icon = GamingTileIcon.SYMBOL_TRIANGLE,
        xFraction = 0.16f,
        yFraction = 0.19f,
        tileSize = 54.dp,
        iconSize = 24.dp,
        baseRotationDeg = -14f,
        tiltRangeDeg = 3.5f,
        bobAmplitudeDp = 8f,
        phaseOffsetRad = 0.4f,
        depthAlpha = 0.72f,
        useLimeIcon = true
    ),
    FloatingTileSpec(
        icon = GamingTileIcon.SYMBOL_CIRCLE,
        xFraction = 0.84f,
        yFraction = 0.21f,
        tileSize = 56.dp,
        iconSize = 24.dp,
        baseRotationDeg = 12f,
        tiltRangeDeg = 3.0f,
        bobAmplitudeDp = 10f,
        phaseOffsetRad = 1.9f,
        depthAlpha = 0.74f,
        useLimeIcon = false
    ),
    FloatingTileSpec(
        icon = GamingTileIcon.SYMBOL_SQUARE,
        xFraction = 0.12f,
        yFraction = 0.56f,
        tileSize = 52.dp,
        iconSize = 22.dp,
        baseRotationDeg = 10f,
        tiltRangeDeg = 2.8f,
        bobAmplitudeDp = 7f,
        phaseOffsetRad = 3.6f,
        depthAlpha = 0.65f,
        useLimeIcon = false
    ),
    FloatingTileSpec(
        icon = GamingTileIcon.SYMBOL_CROSS,
        xFraction = 0.88f,
        yFraction = 0.54f,
        tileSize = 54.dp,
        iconSize = 23.dp,
        baseRotationDeg = -11f,
        tiltRangeDeg = 3.2f,
        bobAmplitudeDp = 9f,
        phaseOffsetRad = 5.0f,
        depthAlpha = 0.68f,
        useLimeIcon = true
    ),

    // Mid depth layer (crisp secondary gaming icons)
    FloatingTileSpec(
        icon = GamingTileIcon.HEADPHONES,
        xFraction = 0.23f,
        yFraction = 0.38f,
        tileSize = 72.dp,
        iconSize = 33.dp,
        baseRotationDeg = -8f,
        tiltRangeDeg = 2.5f,
        bobAmplitudeDp = 11f,
        phaseOffsetRad = 1.1f,
        depthAlpha = 0.90f,
        useLimeIcon = false
    ),
    FloatingTileSpec(
        icon = GamingTileIcon.TROPHY,
        xFraction = 0.77f,
        yFraction = 0.37f,
        tileSize = 74.dp,
        iconSize = 34.dp,
        baseRotationDeg = 9f,
        tiltRangeDeg = 2.4f,
        bobAmplitudeDp = 12f,
        phaseOffsetRad = 2.8f,
        depthAlpha = 0.92f,
        useLimeIcon = true
    ),
    FloatingTileSpec(
        icon = GamingTileIcon.DPAD,
        xFraction = 0.50f,
        yFraction = 0.60f,
        tileSize = 66.dp,
        iconSize = 32.dp,
        baseRotationDeg = -3f,
        tiltRangeDeg = 2.0f,
        bobAmplitudeDp = 8f,
        phaseOffsetRad = 4.2f,
        depthAlpha = 0.85f,
        useLimeIcon = false
    ),

    // Hero foreground focal tile
    FloatingTileSpec(
        icon = GamingTileIcon.CONTROLLER,
        xFraction = 0.50f,
        yFraction = 0.36f,
        tileSize = 104.dp,
        iconSize = 50.dp,
        baseRotationDeg = -2f,
        tiltRangeDeg = 1.8f,
        bobAmplitudeDp = 10f,
        phaseOffsetRad = 0.0f,
        depthAlpha = 1.0f,
        isHero = true,
        useLimeIcon = true
    )
)

@Composable
fun AuthScreen(
    onAuthSuccess: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        // Let the initial frame finish WindowManager sync before querying Credential Manager IPC
        delay(350)
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = onAuthSuccess,
            onUnauthenticated = {},
            scope = scope
        )
    }

    val infiniteTransition = rememberInfiniteTransition(label = "floating_glass_icons")
    val driftPhaseState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7_800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "tile_drift_phase"
    )
    val glowPulseState = infiniteTransition.animateFloat(
        initialValue = 0.16f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4_400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "radial_glow_pulse"
    )

    val bottomVignetteBrush = remember {
        Brush.verticalGradient(
            0.0f to Color.Transparent,
            0.50f to Color.Transparent,
            0.70f to ObsidianBlack.copy(alpha = 0.68f),
            0.84f to ObsidianBlack.copy(alpha = 0.96f),
            1.0f to ObsidianBlack
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack)
            .drawWithCache {
                val centerOffset = Offset(size.width * 0.5f, size.height * 0.30f)
                val primaryRadius = size.width * 0.88f
                val primaryBrush = Brush.radialGradient(
                    colors = listOf(
                        NeonLime,
                        NeonLime.copy(alpha = 0.36f),
                        NeonLime.copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = centerOffset,
                    radius = primaryRadius
                )
                val rimCenter = Offset(size.width * 0.5f, -size.height * 0.04f)
                val rimRadius = size.width * 0.65f
                val rimBrush = Brush.radialGradient(
                    colors = listOf(
                        NeonLime.copy(alpha = 0.45f),
                        Color.Transparent
                    ),
                    center = rimCenter,
                    radius = rimRadius
                )
                onDrawBehind {
                    val pulse = glowPulseState.value
                    drawCircle(
                        brush = primaryBrush,
                        radius = primaryRadius,
                        center = centerOffset,
                        alpha = pulse
                    )
                    drawCircle(
                        brush = rimBrush,
                        radius = rimRadius,
                        center = rimCenter,
                        alpha = pulse
                    )
                }
            }
    ) {
        // Floating glassmorphic gaming icon tiles behind the foreground content
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize()
        ) {
            val containerWidth = maxWidth
            val containerHeight = maxHeight

            FloatingGamingTiles.forEach { spec ->
                val centerX = containerWidth * spec.xFraction - (spec.tileSize / 2)
                val centerY = containerHeight * spec.yFraction - (spec.tileSize / 2)

                FloatingGlassIconTile(
                    spec = spec,
                    driftPhaseState = driftPhaseState,
                    modifier = Modifier.offset(x = centerX, y = centerY)
                )
            }

            // Soft bottom obsidian vignette so the Sign-In title and button stay ultra-crisp
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bottomVignetteBrush)
            )
        }

        // Foreground: Minimal glowing Ludex dot logo + bottom Sign-In CTA
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(11.dp)
                        .drawWithCache {
                            val glowCenter = Offset(size.width / 2f, size.height / 2f)
                            val glowRadius = size.maxDimension * 1.45f
                            val glowBrush = Brush.radialGradient(
                                colors = listOf(
                                    NeonLime.copy(alpha = 0.55f),
                                    Color.Transparent
                                ),
                                center = glowCenter,
                                radius = glowRadius
                            )
                            onDrawBehind {
                                drawCircle(
                                    brush = glowBrush,
                                    radius = glowRadius,
                                    center = glowCenter
                                )
                            }
                        }
                        .clip(RoundedCornerShape(3.dp))
                        .background(AuthPrimaryGreen)
                )
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 440.dp)
                    .navigationBarsPadding()
                    .padding(horizontal = 26.dp, vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = stringResource(R.string.auth_title),
                    style = MaterialTheme.typography.displaySmall,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.auth_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MutedText,
                    textAlign = TextAlign.Center
                )

                if (errorMessage != null) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF2D1517).copy(alpha = 0.92f),
                        border = BorderStroke(1.dp, Color(0xFFF27272).copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFFB4AB),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(26.dp))
                Button(
                    onClick = {
                        errorMessage = null
                        isLoading = true
                        onGoogleSignInClicked(
                            context = context,
                            credentialManager = credentialManager,
                            onAuthSuccess = {
                                isLoading = false
                                onAuthSuccess()
                            },
                            onAuthError = { msg ->
                                isLoading = false
                                errorMessage = msg
                            },
                            scope = scope,
                            onAuthCancelled = {
                                isLoading = false
                            }
                        )
                    },
                    enabled = !isLoading,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AuthPrimaryGreen,
                        contentColor = Color(0xFF0E1405),
                        disabledContainerColor = AuthPrimaryGreen.copy(alpha = 0.55f),
                        disabledContentColor = Color(0xFF0E1405)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("google_sign_in_button")
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = Color(0xFF0E1405)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.auth_signing_in),
                            style = MaterialTheme.typography.titleMedium
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.AccountCircle,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.auth_google_button),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CloudDone,
                        contentDescription = null,
                        tint = SubtleText,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = stringResource(R.string.auth_privacy_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = SubtleText,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingGlassIconTile(
    spec: FloatingTileSpec,
    driftPhaseState: State<Float>,
    modifier: Modifier = Modifier
) {
    val cornerRadius = if (spec.isHero) 26.dp else 18.dp
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val tintColor = remember(spec.useLimeIcon) {
        if (spec.useLimeIcon) NeonLime else Color.White.copy(alpha = 0.90f)
    }
    val tileFillBrush = remember(spec.isHero) {
        if (spec.isHero) {
            Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.12f),
                    Color(0xFF141911).copy(alpha = 0.78f)
                )
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.08f),
                    Color.White.copy(alpha = 0.03f)
                )
            )
        }
    }
    val borderBrush = remember(spec.isHero, spec.useLimeIcon) {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = if (spec.isHero) 0.30f else 0.18f),
                Color.White.copy(alpha = 0.06f),
                NeonLime.copy(alpha = if (spec.isHero) 0.48f else if (spec.useLimeIcon) 0.30f else 0.14f)
            )
        )
    }
    val sheenBrush = remember(spec.isHero) {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = if (spec.isHero) 0.14f else 0.07f),
                Color.Transparent,
                NeonLime.copy(alpha = if (spec.isHero) 0.09f else 0.03f)
            ),
            start = Offset(0f, 0f),
            end = Offset(180f, 180f)
        )
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(spec.tileSize)
            .graphicsLayer {
                val wave = sin((driftPhaseState.value + spec.phaseOffsetRad).toDouble()).toFloat()
                translationY = wave * spec.bobAmplitudeDp * density
                rotationZ = spec.baseRotationDeg + (wave * spec.tiltRangeDeg)
                alpha = spec.depthAlpha
            }
            .then(
                if (spec.isHero) {
                    Modifier.drawWithCache {
                        val haloCenter = Offset(size.width / 2f, size.height / 2f)
                        val haloRadius = size.maxDimension * 0.92f
                        val haloBrush = Brush.radialGradient(
                            colors = listOf(
                                NeonLime.copy(alpha = 0.28f),
                                NeonLime.copy(alpha = 0.08f),
                                Color.Transparent
                            ),
                            center = haloCenter,
                            radius = haloRadius
                        )
                        onDrawBehind {
                            drawCircle(
                                brush = haloBrush,
                                radius = haloRadius,
                                center = haloCenter
                            )
                        }
                    }
                } else {
                    Modifier
                }
            )
            .background(brush = tileFillBrush, shape = shape)
            .background(brush = sheenBrush, shape = shape)
            .border(
                width = if (spec.isHero) 1.25.dp else 1.dp,
                brush = borderBrush,
                shape = shape
            )
    ) {

        when (spec.icon) {
            GamingTileIcon.CONTROLLER -> Icon(
                imageVector = Icons.Rounded.SportsEsports,
                contentDescription = null,
                tint = tintColor,
                modifier = Modifier.size(spec.iconSize)
            )
            GamingTileIcon.HEADPHONES -> Icon(
                imageVector = Icons.Rounded.Headphones,
                contentDescription = null,
                tint = tintColor,
                modifier = Modifier.size(spec.iconSize)
            )
            GamingTileIcon.TROPHY -> Icon(
                imageVector = Icons.Rounded.EmojiEvents,
                contentDescription = null,
                tint = tintColor,
                modifier = Modifier.size(spec.iconSize)
            )
            GamingTileIcon.DPAD -> DpadVectorIcon(
                color = tintColor,
                accentColor = NeonLime,
                modifier = Modifier.size(spec.iconSize)
            )
            GamingTileIcon.SYMBOL_TRIANGLE -> ControllerSymbolIcon(
                symbol = spec.icon,
                color = tintColor,
                modifier = Modifier.size(spec.iconSize)
            )
            GamingTileIcon.SYMBOL_CIRCLE -> ControllerSymbolIcon(
                symbol = spec.icon,
                color = tintColor,
                modifier = Modifier.size(spec.iconSize)
            )
            GamingTileIcon.SYMBOL_CROSS -> ControllerSymbolIcon(
                symbol = spec.icon,
                color = tintColor,
                modifier = Modifier.size(spec.iconSize)
            )
            GamingTileIcon.SYMBOL_SQUARE -> ControllerSymbolIcon(
                symbol = spec.icon,
                color = tintColor,
                modifier = Modifier.size(spec.iconSize)
            )
        }
    }
}

@Composable
private fun DpadVectorIcon(
    color: Color,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.drawWithCache {
            val armThickness = size.minDimension * 0.30f
            val armLength = size.minDimension * 0.86f
            val corner = CornerRadius(armThickness * 0.28f, armThickness * 0.28f)
            val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            val fillTint = color.copy(alpha = 0.14f)
            val hTopLeft = Offset((size.width - armLength) / 2f, (size.height - armThickness) / 2f)
            val hSize = Size(armLength, armThickness)
            val vTopLeft = Offset((size.width - armThickness) / 2f, (size.height - armLength) / 2f)
            val vSize = Size(armThickness, armLength)
            val dotRadius = size.minDimension * 0.085f

            onDrawBehind {
                drawRoundRect(color = fillTint, topLeft = hTopLeft, size = hSize, cornerRadius = corner)
                drawRoundRect(color = color, topLeft = hTopLeft, size = hSize, cornerRadius = corner, style = stroke)
                drawRoundRect(color = fillTint, topLeft = vTopLeft, size = vSize, cornerRadius = corner)
                drawRoundRect(color = color, topLeft = vTopLeft, size = vSize, cornerRadius = corner, style = stroke)
                drawCircle(color = accentColor, radius = dotRadius, center = center)
            }
        }
    )
}

@Composable
private fun ControllerSymbolIcon(
    symbol: GamingTileIcon,
    color: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.drawWithCache {
            val strokeWidth = 2.4.dp.toPx()
            val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val inset = strokeWidth * 1.1f
            val drawW = size.width - inset * 2f
            val drawH = size.height - inset * 2f
            val trianglePath = if (symbol == GamingTileIcon.SYMBOL_TRIANGLE) {
                Path().apply {
                    moveTo(size.width / 2f, inset)
                    lineTo(size.width - inset, size.height - inset)
                    lineTo(inset, size.height - inset)
                    close()
                }
            } else {
                null
            }
            val circleRadius = minOf(drawW, drawH) / 2f
            val squareTopLeft = Offset(inset + drawW * 0.05f, inset + drawH * 0.05f)
            val squareSize = Size(drawW * 0.90f, drawH * 0.90f)
            val squareCorner = CornerRadius(3.dp.toPx(), 3.dp.toPx())

            onDrawBehind {
                when (symbol) {
                    GamingTileIcon.SYMBOL_TRIANGLE -> {
                        if (trianglePath != null) {
                            drawPath(path = trianglePath, color = color, style = stroke)
                        }
                    }
                    GamingTileIcon.SYMBOL_CIRCLE -> {
                        drawCircle(color = color, radius = circleRadius, center = center, style = stroke)
                    }
                    GamingTileIcon.SYMBOL_CROSS -> {
                        drawLine(
                            color = color,
                            start = Offset(inset + drawW * 0.06f, inset + drawH * 0.06f),
                            end = Offset(size.width - inset - drawW * 0.06f, size.height - inset - drawH * 0.06f),
                            strokeWidth = strokeWidth,
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            color = color,
                            start = Offset(size.width - inset - drawW * 0.06f, inset + drawH * 0.06f),
                            end = Offset(inset + drawW * 0.06f, size.height - inset - drawH * 0.06f),
                            strokeWidth = strokeWidth,
                            cap = StrokeCap.Round
                        )
                    }
                    GamingTileIcon.SYMBOL_SQUARE -> {
                        drawRoundRect(
                            color = color,
                            topLeft = squareTopLeft,
                            size = squareSize,
                            cornerRadius = squareCorner,
                            style = stroke
                        )
                    }
                    else -> Unit
                }
            }
        }
    )
}
