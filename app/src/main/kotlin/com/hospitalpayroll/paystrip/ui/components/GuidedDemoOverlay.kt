package com.hospitalpayroll.paystrip.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hospitalpayroll.paystrip.domain.model.UserRole
import com.hospitalpayroll.paystrip.ui.navigation.Routes
import com.hospitalpayroll.paystrip.ui.theme.LocalLanguageCode
import com.hospitalpayroll.paystrip.ui.theme.LocalPayStripColors
import com.hospitalpayroll.paystrip.ui.theme.LocalReducedMotion
import com.hospitalpayroll.paystrip.ui.theme.LocalizationDigits
import com.hospitalpayroll.paystrip.ui.theme.PayStripTypography
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

class DemoTargetRegistry {
    val boundsMap = mutableStateMapOf<String, Rect>()

    fun register(key: String, bounds: Rect) {
        if (bounds.width > 0f && bounds.height > 0f) {
            boundsMap[key] = bounds
        }
    }
}

val LocalDemoTargetRegistry = staticCompositionLocalOf<DemoTargetRegistry?> { null }

fun Modifier.demoTarget(key: String): Modifier = composed {
    val registry = LocalDemoTargetRegistry.current
    if (registry == null) this
    else this.onGloballyPositioned { coords ->
        if (coords.isAttached) {
            registry.register(key, coords.boundsInRoot())
        }
    }
}

data class DemoWalkthroughStep(
    val targetKey: String,
    val route: String,
    val roleToPreview: UserRole?,
    val roleChanged: Boolean,
    val titleEn: String,
    val titleGu: String,
    val descriptionEn: String,
    val descriptionGu: String
)

object HospitalDemoTourSteps {
    val steps: List<DemoWalkthroughStep> = listOf(
        DemoWalkthroughStep(
            targetKey = "demo_dept_setup",
            route = Routes.DEPARTMENTS,
            roleToPreview = UserRole.ADMIN,
            roleChanged = true,
            titleEn = "1. Set Department & Category",
            titleGu = "૧. વિભાગ અને શ્રેણી સેટ કરો",
            descriptionEn = "Configure department & category base pay here so new staff fill pay rules automatically.",
            descriptionGu = "વિભાગ અને શ્રેણીનો બેઝિક પગાર સેટ કરો જેથી નવા સ્ટાફનો પગાર આપમેળે ભરાય."
        ),
        DemoWalkthroughStep(
            targetKey = "demo_add_employee",
            route = Routes.EMPLOYEES,
            roleToPreview = UserRole.ADMIN,
            roleChanged = false,
            titleEn = "2. Add Employee",
            titleGu = "૨. કર્મચારી ઉમેરો",
            descriptionEn = "Tap 'Add employee' as Admin HR to onboard staff with salary defaults & barcode ID.",
            descriptionGu = "'કર્મચારી ઉમેરો' પર ટૅપ કરી નવા સ્ટાફને પગાર નિયમો અને બારકોડ ID સાથે ઉમેરો."
        ),
        DemoWalkthroughStep(
            targetKey = "demo_calendar_sync",
            route = Routes.ADD_INPUTS,
            roleToPreview = UserRole.OPERATOR,
            roleChanged = true,
            titleEn = "3. Add Input for Employee",
            titleGu = "૩. કર્મચારી ઇનપુટ ઉમેરો",
            descriptionEn = "Operator syncs attendance or enters days/OT & CSV import. Unpaid leave auto-calculates.",
            descriptionGu = "ઓપરેટર હાજરી સિંક કરે અથવા દિવસો/OT અને CSV દાખલ કરે. રજા આપમેળે ગણાય."
        ),
        DemoWalkthroughStep(
            targetKey = "demo_approve_lock",
            route = Routes.FINALIZE_LOCK,
            roleToPreview = UserRole.ADMIN,
            roleChanged = true,
            titleEn = "4. Finalize & Lock Payroll",
            titleGu = "૪. ફાઇનલ અને લોક કરો",
            descriptionEn = "Admin reviews calculated net totals and locks the payroll run to issue staff payslips.",
            descriptionGu = "એડમિન ગણતરી ચકાસી બાયોમેટ્રિક/PIN વડે પેરોલ લોક કરીને પેસ્લિપ જારી કરે છે."
        ),
        DemoWalkthroughStep(
            targetKey = "demo_record_paid",
            route = Routes.PAYMENTS,
            roleToPreview = UserRole.ADMIN,
            roleChanged = false,
            titleEn = "5. Payment & Paid Receipt",
            titleGu = "૫. ચુકવણી અને PAID રસીદ",
            descriptionEn = "Admin records bank reference to lock PAID permanently; tap any row for its Paid receipt.",
            descriptionGu = "એડમિન બેંક સંદર્ભ વડે PAID લોક કરે છે; ચૂકવાયેલ રસીદ જોવા કર્મચારી પર ટૅપ કરો."
        ),
        DemoWalkthroughStep(
            targetKey = "demo_reports_chart",
            route = Routes.REPORTS,
            roleToPreview = UserRole.ADMIN,
            roleChanged = false,
            titleEn = "6. Payroll Reports",
            titleGu = "૬. પેરોલ રિપોર્ટ્સ",
            descriptionEn = "Admin reviews monthly trends, department spend, Gross vs Net waterfall & attendance.",
            descriptionGu = "એડમિન માસિક વલણ, વિભાગ ખર્ચ, ગ્રોસ-નેટ ચાર્ટ અને હાજરી વિશ્લેષણ જુઓ."
        ),
        DemoWalkthroughStep(
            targetKey = "demo_export_center",
            route = Routes.EXPORT_CENTER,
            roleToPreview = UserRole.ADMIN,
            roleChanged = true,
            titleEn = "7. Export Center",
            titleGu = "૭. એક્સપોર્ટ સેન્ટર",
            descriptionEn = "Admin exports CSV, multi-sheet Excel (.xlsx) & PDF registers across all 11 datasets.",
            descriptionGu = "એડમિન ૧૧ ડેટાસેટ માટે CSV, Excel (.xlsx) અને PDF રજીસ્ટર એક્સપોર્ટ કરે છે."
        )
    )
}

@Composable
fun GuidedDemoOverlay(
    visible: Boolean,
    stepIndex: Int,
    steps: List<DemoWalkthroughStep>,
    registry: DemoTargetRegistry,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit
) {
    val colors = LocalPayStripColors.current
    val langCode = LocalLanguageCode.current
    val reducedMotion = LocalReducedMotion.current
    val density = LocalDensity.current

    AnimatedVisibility(
        visible = visible && stepIndex in steps.indices,
        enter = fadeIn(tween(200)),
        exit = fadeOut(tween(160))
    ) {
        val step = steps[stepIndex]
        val rawTarget = registry.boundsMap[step.targetKey]

        val pulseTransition = rememberInfiniteTransition(label = "spotlightPulse")
        val pulseAlpha by pulseTransition.animateFloat(
            initialValue = 0.85f,
            targetValue = if (reducedMotion) 0.85f else 0.30f,
            animationSpec = infiniteRepeatable(
                animation = tween(850, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "ringPulse"
        )

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val screenW = with(density) { maxWidth.toPx() }
            val screenH = with(density) { maxHeight.toPx() }
            val fallbackRect = Rect(
                left = screenW * 0.14f,
                top = screenH * 0.18f,
                right = screenW * 0.86f,
                bottom = screenH * 0.28f
            )
            val padPx = with(density) { 8.dp.toPx() }
            val targetRect = (rawTarget ?: fallbackRect).let { r ->
                Rect(
                    left = (r.left - padPx).coerceAtLeast(6f),
                    top = (r.top - padPx).coerceAtLeast(6f),
                    right = (r.right + padPx).coerceAtMost(screenW - 6f),
                    bottom = (r.bottom + padPx).coerceAtMost(screenH - 6f)
                )
            }

            val animLeft by animateFloatAsState(targetRect.left, tween(240, easing = FastOutSlowInEasing), label = "l")
            val animTop by animateFloatAsState(targetRect.top, tween(240, easing = FastOutSlowInEasing), label = "t")
            val animRight by animateFloatAsState(targetRect.right, tween(240, easing = FastOutSlowInEasing), label = "r")
            val animBottom by animateFloatAsState(targetRect.bottom, tween(240, easing = FastOutSlowInEasing), label = "b")

            val boxW = (animRight - animLeft).coerceAtLeast(48f)
            val boxH = (animBottom - animTop).coerceAtLeast(40f)
            val boxCx = animLeft + boxW / 2f
            val boxCy = animTop + boxH / 2f

            val placeCardAtTop = boxCy > screenH * 0.50f
            var cardBounds by remember(stepIndex) { mutableStateOf<Rect?>(null) }

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            ) {
                drawRect(color = Color.Black.copy(alpha = 0.46f))

                val cornerPx = 14.dp.toPx()
                drawRoundRect(
                    color = Color.Transparent,
                    topLeft = Offset(animLeft, animTop),
                    size = Size(boxW, boxH),
                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                    blendMode = BlendMode.Clear
                )

                drawRoundRect(
                    color = Color(0xFFFFC845).copy(alpha = pulseAlpha),
                    topLeft = Offset(animLeft - 4.dp.toPx(), animTop - 4.dp.toPx()),
                    size = Size(boxW + 8.dp.toPx(), boxH + 8.dp.toPx()),
                    cornerRadius = CornerRadius(cornerPx + 4f, cornerPx + 4f),
                    style = Stroke(width = 3.dp.toPx())
                )
                drawRoundRect(
                    color = Color(0xFF36BDB5),
                    topLeft = Offset(animLeft, animTop),
                    size = Size(boxW, boxH),
                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                    style = Stroke(width = 2.5.dp.toPx())
                )

                val cRect = cardBounds
                val startY = when {
                    cRect != null && placeCardAtTop -> cRect.bottom + 4.dp.toPx()
                    cRect != null && !placeCardAtTop -> cRect.top - 4.dp.toPx()
                    placeCardAtTop -> screenH * 0.25f
                    else -> screenH * 0.72f
                }
                val startX = cRect?.let { (it.left + it.right) / 2f } ?: (screenW / 2f)
                val endY = if (placeCardAtTop) animTop - 6.dp.toPx() else animBottom + 6.dp.toPx()
                val endX = boxCx.coerceIn(screenW * 0.15f, screenW * 0.85f)

                val dy = (endY - startY)
                val ctrlX = (startX + endX) / 2f + if (boxCx < screenW * 0.5f) 38.dp.toPx() else -38.dp.toPx()
                val ctrlY = startY + dy * 0.48f

                val arrowPath = Path().apply {
                    moveTo(startX, startY)
                    quadraticTo(ctrlX, ctrlY, endX, endY)
                }
                val arrowColor = Color(0xFFFFC845)
                drawPath(arrowPath, color = arrowColor, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))

                val endAngle = atan2(endY - ctrlY, endX - ctrlX)
                val headLen = 12.dp.toPx()
                val spread = 0.55f
                val headPath = Path().apply {
                    moveTo(endX, endY)
                    lineTo(endX - headLen * cos(endAngle - spread), endY - headLen * sin(endAngle - spread))
                    moveTo(endX, endY)
                    lineTo(endX - headLen * cos(endAngle + spread), endY - headLen * sin(endAngle + spread))
                }
                drawPath(headPath, color = arrowColor, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
                drawCircle(color = arrowColor, radius = 4.dp.toPx(), center = Offset(endX, endY))
            }

            val roleLabel = step.roleToPreview?.let { r ->
                if (langCode == "gu") {
                    when (r) {
                        UserRole.ADMIN -> "એડમિન"
                        UserRole.OPERATOR -> "ઓપરેટર"
                        UserRole.EMPLOYEE -> "કર્મચારી"
                    }
                } else r.label
            } ?: "Demo"
            val rolePillBg = when (step.roleToPreview) {
                UserRole.ADMIN -> Color(0xFF0B6E69)
                UserRole.OPERATOR -> Color(0xFF5E35B1)
                else -> colors.primary
            }

            Surface(
                modifier = Modifier
                    .align(if (placeCardAtTop) Alignment.TopCenter else Alignment.BottomCenter)
                    .padding(horizontal = 14.dp, vertical = 14.dp)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .fillMaxWidth()
                    .onGloballyPositioned { coords ->
                        if (coords.isAttached) cardBounds = coords.boundsInRoot()
                    },
                shape = RoundedCornerShape(16.dp),
                color = colors.card,
                shadowElevation = 12.dp,
                border = BorderStroke(1.5.dp, colors.primary)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = rolePillBg
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (step.roleChanged) Icons.Rounded.SwapHoriz else Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = if (step.roleChanged) {
                                        if (langCode == "gu") "ભૂમિકા બદલાઈ: $roleLabel" else "Role: $roleLabel"
                                    } else {
                                        roleLabel
                                    },
                                    style = PayStripTypography.Caption,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }

                        Text(
                            text = LocalizationDigits.localizeDisplayNumbers("${stepIndex + 1} / ${steps.size}", langCode),
                            style = PayStripTypography.Caption,
                            fontWeight = FontWeight.Bold,
                            color = colors.primary
                        )

                        Spacer(Modifier.weight(1f))

                        IconButton(onClick = onClose, modifier = Modifier.size(26.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close demo", tint = colors.muted, modifier = Modifier.size(16.dp))
                        }
                    }

                    Text(
                        text = LocalizationDigits.localizeDisplayNumbers(
                            if (langCode == "gu") step.titleGu else step.titleEn,
                            langCode
                        ),
                        style = PayStripTypography.BodyBold.copy(fontSize = 15.sp),
                        color = colors.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Text(
                        text = LocalizationDigits.localizeDisplayNumbers(
                            if (langCode == "gu") step.descriptionGu else step.descriptionEn,
                            langCode
                        ),
                        style = PayStripTypography.Caption.copy(fontSize = 12.5.sp, lineHeight = 17.sp),
                        color = colors.muted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            steps.indices.forEach { idx ->
                                Box(
                                    modifier = Modifier
                                        .height(5.dp)
                                        .weight(if (idx == stepIndex) 2f else 1f)
                                        .background(
                                            color = when {
                                                idx == stepIndex -> colors.primary
                                                idx < stepIndex -> colors.green
                                                else -> colors.line
                                            },
                                            shape = CircleShape
                                        )
                                )
                            }
                        }

                        if (stepIndex > 0) {
                            OutlinedButton(
                                onClick = onPrevious,
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(3.dp))
                                Text(if (langCode == "gu") "પાછળ" else "Back", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        } else {
                            TextButton(
                                onClick = onClose,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Text(if (langCode == "gu") "છોડો" else "Skip", color = colors.muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        val isLast = stepIndex == steps.lastIndex
                        Button(
                            onClick = if (isLast) onClose else onNext,
                            colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Text(
                                text = when {
                                    isLast && langCode == "gu" -> "પૂર્ણ"
                                    isLast -> "Finish"
                                    langCode == "gu" -> "આગળ"
                                    else -> "Next"
                                },
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = if (isLast) Icons.Rounded.CheckCircle else Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
