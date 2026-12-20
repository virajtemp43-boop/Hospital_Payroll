package com.hospitalpayroll.paystrip.ui.components

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.oned.Code128Writer
import com.google.zxing.qrcode.QRCodeWriter
import com.hospitalpayroll.paystrip.R
import com.hospitalpayroll.paystrip.data.security.BiometricAuthHelper
import com.hospitalpayroll.paystrip.domain.model.*
import com.hospitalpayroll.paystrip.ui.theme.LocalLanguageCode
import com.hospitalpayroll.paystrip.ui.theme.LocalPayStripColors
import com.hospitalpayroll.paystrip.ui.theme.LocalReducedMotion
import com.hospitalpayroll.paystrip.ui.theme.PayStripTypography
import com.hospitalpayroll.paystrip.ui.theme.appStr
import com.hospitalpayroll.paystrip.ui.theme.locDigits
import java.io.File

@Composable
fun PayrollRunState.localizedLabel(): String = when (this) {
    PayrollRunState.DRAFT -> appStr(R.string.run_draft)
    PayrollRunState.INPUT_VALIDATION -> appStr(R.string.run_validating)
    PayrollRunState.CALCULATED -> appStr(R.string.run_calculated)
    PayrollRunState.FINALIZED_LOCKED -> appStr(R.string.run_locked)
}

@Composable
fun EmployeeReadiness.localizedLabel(): String = when (this) {
    EmployeeReadiness.READY -> appStr(R.string.status_ready)
    EmployeeReadiness.PENDING -> appStr(R.string.status_pending)
    EmployeeReadiness.BLOCKED -> appStr(R.string.status_blocked)
}

@Composable
fun UserRole.localizedLabel(): String = when (this) {
    UserRole.EMPLOYEE -> appStr(R.string.role_employee)
    UserRole.OPERATOR -> appStr(R.string.role_operator)
    UserRole.ADMIN -> appStr(R.string.role_admin)
}

@Composable
fun Department.localizedLabel(): String = when (this) {
    Department.NURSING -> appStr(R.string.dept_nursing)
    Department.LABORATORY -> appStr(R.string.dept_laboratory)
    Department.PHARMACY -> appStr(R.string.dept_pharmacy)
    Department.ADMINISTRATION -> appStr(R.string.dept_administration)
}

@Composable
fun RoundingModeSetting.localizedLabel(): String = when (this) {
    RoundingModeSetting.NEAREST_RUPEE -> appStr(R.string.rounding_nearest)
    RoundingModeSetting.EXACT_PAISE -> appStr(R.string.rounding_exact)
}

@Composable
fun AttendanceDayState.localizedLabel(): String = when (this) {
    AttendanceDayState.PRESENT -> appStr(R.string.att_present)
    AttendanceDayState.PAID_LEAVE -> appStr(R.string.att_paid_leave)
    AttendanceDayState.UNPAID_LEAVE -> appStr(R.string.att_unpaid_leave)
    AttendanceDayState.ABSENT -> localizedText("Absent", "ગેરહાજર")
    AttendanceDayState.HALF_DAY -> localizedText("Half day", "અડધો દિવસ")
    AttendanceDayState.WEEKLY_OFF -> localizedText("Weekly off", "સાપ્તાહિક રજા")
    AttendanceDayState.PUBLIC_HOLIDAY -> appStr(R.string.att_holiday)
    AttendanceDayState.NOT_RECORDED -> appStr(R.string.att_not_recorded)
}

@Composable
fun PayslipPaymentStatus.localizedLabel(): String = when (this) {
    PayslipPaymentStatus.PAID -> if (LocalLanguageCode.current == "gu") "ચૂકવાયેલ" else displayName
    PayslipPaymentStatus.NOT_PAID -> if (LocalLanguageCode.current == "gu") "બાકી" else displayName
    PayslipPaymentStatus.NOT_DUE -> if (LocalLanguageCode.current == "gu") "દેવું બાકી નથી" else displayName
}

@Composable
fun localizedText(en: String, gu: String): String =
    if (LocalLanguageCode.current == "gu") gu else en

enum class TactileButtonStyle { PRIMARY, SECONDARY, DANGER }

enum class TagTone { READY, PENDING, BLOCKED }

@Composable
fun HospitalTopBar(
    title: String,
    unreadNoticeCount: Int,
    showBack: Boolean,
    onBack: () -> Unit = {},
    onNoticesClick: (() -> Unit)? = null,
    onSettingsClick: (() -> Unit)? = null,
    trailingAction: (@Composable () -> Unit)? = null
) {
    val colors = LocalPayStripColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Surface(color = colors.headerBg, contentColor = Color.White) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showBack) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }
                } else {
                    HospitalCrossBadge(size = 34.dp, bgColor = Color.White, crossColor = Color(0xFF0A6E69))
                    Spacer(Modifier.width(10.dp))
                }

                Text(
                    text = title.locDigits(),
                    style = PayStripTypography.PageTitle,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { heading() }
                )

                trailingAction?.invoke()

                if (onNoticesClick != null) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(role = Role.Button, onClick = onNoticesClick)
                            .semantics {
                                contentDescription = if (unreadNoticeCount > 0) {
                                    "Notifications, $unreadNoticeCount new"
                                } else {
                                    "Notifications"
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (unreadNoticeCount > 0) Icons.Rounded.NotificationsActive else Icons.Rounded.Notifications,
                            contentDescription = null,
                            tint = Color.White
                        )
                        if (unreadNoticeCount > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 5.dp, end = 4.dp)
                                    .defaultMinSize(minWidth = 18.dp, minHeight = 18.dp)
                                    .clip(CircleShape)
                                    .background(colors.badgeYellow)
                                    .padding(horizontal = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = unreadNoticeCount.locDigits(),
                                    color = colors.badgeYellowInk,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                if (onSettingsClick != null) {
                    IconButton(
                        onClick = onSettingsClick,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Settings",
                            tint = Color.White
                        )
                    }
                }
            }
        }
        HospitalWayStripe()
    }
}

@Composable
fun HospitalWayStripe() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(7.dp)
    ) {
        Box(Modifier.weight(1f).fillMaxHeight().background(Color(0xFF2BB3A3)))
        Box(Modifier.weight(1f).fillMaxHeight().background(Color(0xFF8E6CC0)))
        Box(Modifier.weight(1f).fillMaxHeight().background(Color(0xFF5DA85F)))
        Box(Modifier.weight(1f).fillMaxHeight().background(Color(0xFFE39A3B)))
    }
}

@Composable
fun HospitalCrossBadge(
    size: Dp = 34.dp,
    bgColor: Color = Color.White,
    crossColor: Color = Color(0xFF0A6E69),
    borderColor: Color? = null
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(9.dp))
            .background(bgColor)
            .then(if (borderColor != null) Modifier.border(2.dp, borderColor, RoundedCornerShape(9.dp)) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size * 0.64f)) {
            val u = this.size.width / 22f
            val path = Path().apply {
                moveTo(8 * u, 2 * u); lineTo(14 * u, 2 * u); lineTo(14 * u, 8 * u)
                lineTo(20 * u, 8 * u); lineTo(20 * u, 14 * u); lineTo(14 * u, 14 * u)
                lineTo(14 * u, 20 * u); lineTo(8 * u, 20 * u); lineTo(8 * u, 14 * u)
                lineTo(2 * u, 14 * u); lineTo(2 * u, 8 * u); lineTo(8 * u, 8 * u); close()
            }
            drawPath(path, crossColor)
        }
    }
}

@Composable
fun CrossSectionHeader(text: String, modifier: Modifier = Modifier) {
    val colors = LocalPayStripColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics { heading() },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.LocalHospital,
            contentDescription = null,
            tint = if (colors.isDark) colors.primary else Color(0xFF0A6E69),
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text.locDigits(),
            style = PayStripTypography.SectionTitle,
            color = if (colors.isDark) colors.primary else Color(0xFF0A5C5A)
        )
    }
}

@Composable
fun TactileButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: TactileButtonStyle = TactileButtonStyle.PRIMARY,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null
) {
    val colors = LocalPayStripColors.current
    val reducedMotion = LocalReducedMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressOffset = if (pressed && enabled && !reducedMotion) 3.dp else 0.dp

    val bgColor = when (style) {
        TactileButtonStyle.PRIMARY -> colors.primary
        TactileButtonStyle.SECONDARY -> colors.card
        TactileButtonStyle.DANGER -> colors.card
    }
    val fgColor = when (style) {
        TactileButtonStyle.PRIMARY -> colors.onPrimary
        TactileButtonStyle.SECONDARY -> colors.primary
        TactileButtonStyle.DANGER -> colors.red
    }
    val shadowColor = when (style) {
        TactileButtonStyle.PRIMARY -> colors.primaryShadow
        TactileButtonStyle.SECONDARY -> colors.secondaryShadow
        TactileButtonStyle.DANGER -> colors.dangerShadow
    }
    val borderStroke = when (style) {
        TactileButtonStyle.PRIMARY -> null
        TactileButtonStyle.SECONDARY -> BorderStroke(2.dp, colors.primary)
        TactileButtonStyle.DANGER -> BorderStroke(2.dp, colors.red)
    }

    Box(
        modifier = modifier
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(10.dp))
    ) {
        if (enabled && (!pressed || reducedMotion)) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .padding(top = 4.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(shadowColor)
            )
        }
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(top = pressOffset, bottom = 4.dp - pressOffset)
                .clip(RoundedCornerShape(10.dp))
                .clickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick
                ),
            shape = RoundedCornerShape(10.dp),
            color = if (enabled) bgColor else bgColor.copy(alpha = 0.45f),
            border = borderStroke
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (leadingIcon != null) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = if (enabled) fgColor else fgColor.copy(alpha = 0.55f),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = text.locDigits(),
                    color = if (enabled) fgColor else fgColor.copy(alpha = 0.55f),
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

private val HospitalTagShape = GenericShape { size, _ ->
    val notch = 9f * (size.height / 24f)
    moveTo(notch, 0f)
    lineTo(size.width, 0f)
    lineTo(size.width, size.height)
    lineTo(notch, size.height)
    lineTo(0f, size.height / 2f)
    close()
}

@Composable
fun HospitalTag(text: String, tone: TagTone, modifier: Modifier = Modifier) {
    val colors = LocalPayStripColors.current
    val (bg, fg, icon) = when (tone) {
        TagTone.READY -> Triple(colors.greenBg, colors.green, Icons.Rounded.CheckCircle)
        TagTone.PENDING -> Triple(colors.amberBg, colors.amber, Icons.Rounded.Schedule)
        TagTone.BLOCKED -> Triple(colors.redBg, colors.red, Icons.Rounded.Error)
    }
    Row(
        modifier = modifier
            .clip(HospitalTagShape)
            .background(bg)
            .padding(start = 13.dp, end = 8.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(13.dp))
        Text(
            text = text.locDigits(),
            color = fg,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
fun StatusNoteBanner(text: String, tone: TagTone, modifier: Modifier = Modifier) {
    val colors = LocalPayStripColors.current
    val (bg, fg, icon) = when (tone) {
        TagTone.READY -> Triple(colors.greenBg, colors.green, Icons.Rounded.CheckCircle)
        TagTone.PENDING -> Triple(colors.amberBg, colors.amber, Icons.Rounded.Info)
        TagTone.BLOCKED -> Triple(colors.redBg, colors.red, Icons.Rounded.ReportProblem)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
        Text(
            text = text.locDigits(),
            color = fg,
            style = PayStripTypography.Body,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun ClipboardChartCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalPayStripColors.current
    Box(modifier = modifier.fillMaxWidth().padding(top = 12.dp)) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = colors.card,
            border = BorderStroke(8.dp, if (colors.isDark) colors.primary else Color(0xFF0A6E69))
        ) {
            Column(
                modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 24.dp, bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = content
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = (-10).dp)
                .width(96.dp)
                .height(24.dp)
                .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                .background(colors.clipMetal)
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(6.dp)
                    .background(colors.clipMetalDark)
            )
        }
    }
}

@Composable
fun SectionBox(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalPayStripColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.line)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            content = content
        )
    }
}

@Composable
fun KeyValueRow(
    label: String,
    value: String,
    showTopDivider: Boolean = true,
    valueColor: Color? = null,
    useMonospaceValue: Boolean = false
) {
    val colors = LocalPayStripColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        if (showTopDivider) {
            HorizontalDivider(color = colors.line)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 52.dp)
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label.locDigits(),
                style = PayStripTypography.Body,
                color = colors.ink,
                modifier = Modifier.weight(1f).padding(end = 12.dp)
            )
            Text(
                text = if (useMonospaceValue) value else value.locDigits(),
                style = if (useMonospaceValue) PayStripTypography.Code else PayStripTypography.BodyBold,
                color = valueColor ?: colors.ink,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1.1f, fill = false)
            )
        }
    }
}

@Composable
fun StaffAvatarCanvas(
    avatar: AvatarVisual,
    size: Dp = 44.dp,
    photoPath: String? = null,
    readinessBorder: EmployeeReadiness? = null,
    showCornerBadge: Boolean = false
) {
    val colors = LocalPayStripColors.current
    val borderColor = when (readinessBorder) {
        EmployeeReadiness.READY -> colors.readyBorder
        EmployeeReadiness.PENDING -> colors.pendingBorder
        EmployeeReadiness.BLOCKED -> colors.blockedBorder
        null -> null
    }

    val customPhoto: ImageBitmap? = remember(photoPath) {
        if (photoPath.isNullOrBlank()) null
        else runCatching {
            val file = File(photoPath)
            if (file.exists()) BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap() else null
        }.getOrNull()
    }

    val parsedHair = remember(avatar.hairPath) {
        runCatching { PathParser().parsePathString(avatar.hairPath).toPath() }.getOrNull()
    }
    val parsedCap = remember(avatar.capPath) {
        if (avatar.capPath.isBlank()) null else runCatching { PathParser().parsePathString(avatar.capPath).toPath() }.getOrNull()
    }
    val parsedMark = remember(avatar.markPath) {
        if (avatar.markPath.isBlank()) null else runCatching { PathParser().parsePathString(avatar.markPath).toPath() }.getOrNull()
    }
    val parsedTool = remember(avatar.toolPath) {
        if (avatar.toolPath.isBlank()) null else runCatching { PathParser().parsePathString(avatar.toolPath).toPath() }.getOrNull()
    }

    Box(modifier = Modifier.size(size)) {
        if (customPhoto != null) {
            Image(
                bitmap = customPhoto,
                contentDescription = "Staff photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(14.dp))
                    .then(
                        if (borderColor != null) Modifier.border(3.dp, borderColor, RoundedCornerShape(14.dp))
                        else Modifier.border(2.dp, colors.line, RoundedCornerShape(14.dp))
                    )
            )
        } else {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(12.dp))
                    .then(
                        if (borderColor != null) Modifier.border(3.dp, borderColor, RoundedCornerShape(12.dp))
                        else Modifier
                    )
            ) {
                val sx = this.size.width / 48f
                val sy = this.size.height / 48f
                drawRoundRect(
                    color = Color(avatar.bgHex),
                    cornerRadius = CornerRadius(12 * sx, 12 * sy)
                )
                scale(sx, sy, pivot = Offset.Zero) {
                    val wearPath = Path().apply {
                        moveTo(8f, 48f)
                        quadraticTo(9f, 33f, 24f, 33f)
                        quadraticTo(39f, 33f, 40f, 48f)
                        close()
                    }
                    drawPath(wearPath, Color(avatar.wearHex))
                    val collar = Path().apply {
                        moveTo(20f, 33f); lineTo(24f, 39f); lineTo(28f, 33f); close()
                    }
                    drawPath(collar, Color(avatar.skinHex))
                    drawCircle(color = Color(avatar.skinHex), radius = 11f, center = Offset(24f, 22f))
                    if (parsedHair != null) drawPath(parsedHair, Color(avatar.hairHex))
                    val eyeColor = Color(0xFF14282E)
                    drawCircle(eyeColor, radius = 1.5f, center = Offset(20f, 23f))
                    drawCircle(eyeColor, radius = 1.5f, center = Offset(28f, 23f))
                    val smile = Path().apply {
                        moveTo(20f, 27f); quadraticTo(24f, 30f, 28f, 27f)
                    }
                    drawPath(smile, eyeColor, style = Stroke(width = 1.4f, cap = StrokeCap.Round))
                    if (parsedCap != null) {
                        drawPath(parsedCap, Color.White)
                        drawPath(parsedCap, Color(avatar.accentHex), style = Stroke(width = 1.2f))
                    }
                    if (parsedMark != null) {
                        drawPath(parsedMark, Color(avatar.accentHex), style = Stroke(width = 2.4f))
                    }
                    if (parsedTool != null) {
                        drawPath(parsedTool, eyeColor, style = Stroke(width = 1.5f))
                    }
                }
            }
        }

        if (showCornerBadge && readinessBorder != null) {
            val badgeBg = when (readinessBorder) {
                EmployeeReadiness.READY -> colors.readyBorder
                EmployeeReadiness.PENDING -> colors.pendingBorder
                EmployeeReadiness.BLOCKED -> colors.blockedBorder
            }
            val badgeFg = if (readinessBorder == EmployeeReadiness.PENDING) Color(0xFF2E2000) else Color.White
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 4.dp, y = (-5).dp)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(badgeBg),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = readinessBorder.symbol,
                    color = badgeFg,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        }
    }
}

/**
 * Real scannable Code-128 Barcode rendered via ZXing.
 */
@Composable
fun StaffBarcodeCanvas(
    code: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalPayStripColors.current
    val bitMatrix = remember(code) {
        runCatching {
            Code128Writer().encode(code, BarcodeFormat.CODE_128, 360, 72)
        }.getOrNull()
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier) {
        if (bitMatrix != null) {
            Surface(
                color = Color.White,
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, colors.line)
            ) {
                Canvas(
                    modifier = Modifier
                        .width(210.dp)
                        .height(44.dp)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    val w = bitMatrix.width
                    val barW = size.width / w.toFloat()
                    for (x in 0 until w) {
                        if (bitMatrix[x, 0]) {
                            drawRect(
                                color = Color(0xFF0F2E33),
                                topLeft = Offset(x * barW, 0f),
                                size = Size(barW + 0.4f, size.height)
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = code,
            style = PayStripTypography.Code,
            color = colors.ink
        )
    }
}

/**
 * Real scannable QR Code rendered via ZXing.
 */
@Composable
fun StaffQrCanvas(
    payload: String,
    size: Dp = 180.dp
) {
    val bitMatrix = remember(payload) {
        runCatching {
            QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 256, 256)
        }.getOrNull()
    }
    if (bitMatrix != null) {
        Surface(
            color = Color.White,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, Color(0xFFDAE2E4))
        ) {
            Canvas(modifier = Modifier.size(size).padding(12.dp)) {
                val n = bitMatrix.width
                val cell = this.size.width / n.toFloat()
                for (y in 0 until n) {
                    for (x in 0 until n) {
                        if (bitMatrix[x, y]) {
                            drawRect(
                                color = Color(0xFF0A5C5A),
                                topLeft = Offset(x * cell, y * cell),
                                size = Size(cell + 0.3f, cell + 0.3f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HospitalIdBadge(
    hospitalName: String,
    fullName: String,
    subtitle: String,
    staffCode: String,
    barcodePayload: String,
    avatar: AvatarVisual,
    photoPath: String? = null,
    onEditPhotoClick: (() -> Unit)? = null,
    onShowQrClick: (() -> Unit)? = null
) {
    val colors = LocalPayStripColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = colors.card,
        border = BorderStroke(1.dp, colors.line),
        shadowElevation = 4.dp
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(bottom = 14.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0A6E69))
                    .padding(top = 9.dp, bottom = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .width(52.dp)
                            .height(9.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(colors.background)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = hospitalName,
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Box(contentAlignment = Alignment.BottomEnd) {
                StaffAvatarCanvas(avatar = avatar, size = 102.dp, photoPath = photoPath)
                if (onEditPhotoClick != null) {
                    Surface(
                        modifier = Modifier
                            .offset(x = 6.dp, y = 6.dp)
                            .size(34.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClick = onEditPhotoClick),
                        color = colors.primary,
                        shape = CircleShape,
                        border = BorderStroke(2.dp, colors.card)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.PhotoCamera,
                                contentDescription = "Change profile photo",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Surface(
                color = Color(avatar.bgHex),
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = staffCode,
                    style = PayStripTypography.Code,
                    color = Color(0xFF14213D),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = fullName,
                style = PayStripTypography.AmountLarge,
                color = colors.ink,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Text(
                text = subtitle.locDigits(),
                style = PayStripTypography.Body,
                color = colors.muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Spacer(Modifier.height(12.dp))
            StaffBarcodeCanvas(code = barcodePayload)
            if (onShowQrClick != null) {
                Spacer(Modifier.height(6.dp))
                TextButton(onClick = onShowQrClick) {
                    Icon(Icons.Rounded.QrCode2, contentDescription = null, tint = colors.primary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Show QR pass", color = colors.primary, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private val PerforatedReceiptShape = GenericShape { size, _ ->
    val r = 14f
    val step = 40f
    moveTo(0f, 0f)
    lineTo(size.width, 0f)
    lineTo(size.width, size.height)
    var x = size.width
    while (x > 0f) {
        val nextX = (x - step).coerceAtLeast(0f)
        val midX = (x + nextX) / 2f
        lineTo(midX + r, size.height)
        quadraticTo(midX, size.height - r * 1.35f, midX - r, size.height)
        lineTo(nextX, size.height)
        x = nextX
    }
    close()
}

@Composable
fun PerforatedPayslipCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalPayStripColors.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(PerforatedReceiptShape),
        color = colors.card,
        shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)
    ) {
        Column(
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
    }
}

@Composable
fun RubberStampBadge(text: String, color: Color? = null) {
    val colors = LocalPayStripColors.current
    val reducedMotion = LocalReducedMotion.current
    val scaleAnim = remember { Animatable(if (reducedMotion) 1f else 1.5f) }
    LaunchedEffect(text) {
        if (!reducedMotion) {
            scaleAnim.animateTo(1f, animationSpec = tween(durationMillis = 220))
        }
    }
    val stampColor = color ?: colors.green
    Box(
        modifier = Modifier
            .scale(scaleAnim.value)
            .rotate(-7f)
            .border(3.dp, stampColor, RoundedCornerShape(10.dp))
            .padding(3.dp)
            .border(1.5.dp, stampColor, RoundedCornerShape(8.dp))
            .padding(horizontal = 18.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            color = stampColor,
            fontSize = 26.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.sp
        )
    }
}

@Composable
fun HospitalSceneBanner(modifier: Modifier = Modifier) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(145.dp)
    ) {
        val sx = size.width / 340f
        val sy = size.height / 160f
        scale(sx, sy, pivot = Offset.Zero) {
            drawLine(Color(0xFF9CC9C2), Offset(0f, 150f), Offset(340f, 150f), strokeWidth = 4f)
            drawRect(Color(0xFFCDE9E4), topLeft = Offset(40f, 62f), size = Size(60f, 88f))
            drawRect(Color(0xFFCDE9E4), topLeft = Offset(240f, 62f), size = Size(60f, 88f))
            drawRect(Color.White, topLeft = Offset(95f, 30f), size = Size(150f, 120f))
            drawRect(Color(0xFF0A6E69), topLeft = Offset(95f, 30f), size = Size(150f, 120f), style = Stroke(3f))
            drawRoundRect(Color(0xFF0A6E69), topLeft = Offset(146f, 14f), size = Size(48f, 44f), cornerRadius = CornerRadius(8f, 8f))
            drawRect(Color.White, topLeft = Offset(164f, 22f), size = Size(12f, 28f))
            drawRect(Color.White, topLeft = Offset(156f, 30f), size = Size(28f, 12f))
            val winColor = Color(0xFF8FCBC3)
            listOf(
                Offset(108f, 70f), Offset(140f, 70f), Offset(178f, 70f), Offset(210f, 70f),
                Offset(108f, 102f), Offset(210f, 102f)
            ).forEach { pos -> drawRect(winColor, pos, Size(22f, 18f)) }
            listOf(
                Offset(52f, 78f), Offset(74f, 78f), Offset(250f, 78f), Offset(272f, 78f)
            ).forEach { pos -> drawRect(winColor, pos, Size(16f, 16f)) }
            drawRect(Color(0xFFCDE9E4), topLeft = Offset(148f, 106f), size = Size(44f, 44f))
            drawRect(Color(0xFF0A6E69), topLeft = Offset(148f, 106f), size = Size(44f, 44f), style = Stroke(3f))
            drawLine(Color(0xFF0A6E69), Offset(170f, 106f), Offset(170f, 150f), strokeWidth = 3f)
            drawLine(Color(0xFF6F5136), Offset(12f, 150f), Offset(12f, 120f), strokeWidth = 5f)
            drawCircle(Color(0xFF4E9A62), radius = 14f, center = Offset(12f, 112f))
            val amb = Path().apply {
                moveTo(262f, 122f); lineTo(300f, 122f); lineTo(318f, 136f)
                lineTo(318f, 148f); lineTo(262f, 148f); close()
            }
            drawPath(amb, Color.White)
            drawPath(amb, Color(0xFF14282E), style = Stroke(2f))
            drawLine(Color(0xFFC0362C), Offset(276f, 127f), Offset(276f, 141f), strokeWidth = 5f)
            drawLine(Color(0xFFC0362C), Offset(269f, 134f), Offset(283f, 134f), strokeWidth = 5f)
            drawCircle(Color(0xFF14282E), radius = 7f, center = Offset(274f, 149f))
            drawCircle(Color(0xFF14282E), radius = 7f, center = Offset(306f, 149f))
        }
    }
}

@Composable
fun SyncStatusBanner(
    offlineMode: Boolean,
    syncStatus: SyncStatus,
    pendingCount: Int,
    onRetrySync: () -> Unit
) {
    if (!offlineMode && syncStatus == SyncStatus.SYNCED && pendingCount == 0) return
    val text = when {
        offlineMode && pendingCount > 0 ->
            localizedText(
                "Offline: $pendingCount draft edit(s) saved in MongoDB Realm. Approval needs a connection.",
                "ઓફલાઇન: $pendingCount ડ્રાફ્ટ ફેરફાર MongoDB Realm માં સુરક્ષિત છે. મંજૂરી માટે ઇન્ટરનેટ જરૂરી છે."
            )
        offlineMode ->
            localizedText(
                "Offline mode: drafts stay in encrypted local Realm DB. Approval needs a connection.",
                "ઓફલાઇન મોડ: ડ્રાફ્ટ એન્ક્રિપ્ટેડ લોકલ Realm DB માં રહેશે. મંજૂરી માટે ઇન્ટરનેટ જરૂરી છે."
            )
        syncStatus == SyncStatus.SYNCING ->
            localizedText("Syncing $pendingCount draft change(s)…", "$pendingCount ડ્રાફ્ટ ફેરફાર સિંક થઈ રહ્યા છે…")
        syncStatus == SyncStatus.QUEUED ->
            localizedText("$pendingCount draft change(s) waiting to sync.", "$pendingCount ડ્રાફ્ટ ફેરફાર સિંક માટે રાહ જુએ છે.")
        syncStatus == SyncStatus.SYNC_FAILED ->
            localizedText("Sync failed. Changes are still saved locally.", "સિંક નિષ્ફળ. ફેરફારો લોકલી સાચવેલા છે.")
        else -> return
    }
    val colors = LocalPayStripColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colors.amberBg
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = colors.amber, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = text.locDigits(),
                color = colors.amber,
                style = PayStripTypography.Caption,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            if (!offlineMode && (syncStatus == SyncStatus.QUEUED || syncStatus == SyncStatus.SYNC_FAILED)) {
                TextButton(onClick = onRetrySync) {
                    Text(localizedText("Sync now", "હમણાં સિંક કરો"), color = colors.amber, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun FilterTabRow(
    titles: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    val colors = LocalPayStripColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth()) {
            titles.forEachIndexed { idx, label ->
                val selected = idx == selectedIndex
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clickable(role = Role.Tab) { onSelect(idx) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = label.locDigits(),
                        color = if (selected) colors.primary else colors.muted,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(if (selected) colors.primary else colors.line)
                    )
                }
            }
        }
    }
}

@Composable
fun PayStripTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "",
    keyboardOptions: androidx.compose.foundation.text.KeyboardOptions = androidx.compose.foundation.text.KeyboardOptions.Default,
    visualTransformation: androidx.compose.ui.text.input.VisualTransformation = androidx.compose.ui.text.input.VisualTransformation.None,
    singleLine: Boolean = true,
    leadingIcon: ImageVector? = null,
    trailingIcon: (@Composable () -> Unit)? = null
) {
    val colors = LocalPayStripColors.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            style = PayStripTypography.Body,
            fontWeight = FontWeight.SemiBold,
            color = colors.ink
        )
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            placeholder = if (placeholder.isNotEmpty()) {
                { Text(placeholder, color = colors.muted) }
            } else null,
            leadingIcon = if (leadingIcon != null) {
                { Icon(leadingIcon, contentDescription = null, tint = colors.muted) }
            } else null,
            trailingIcon = trailingIcon,
            singleLine = singleLine,
            keyboardOptions = keyboardOptions,
            visualTransformation = visualTransformation,
            shape = RoundedCornerShape(8.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = colors.card,
                unfocusedContainerColor = colors.card,
                focusedBorderColor = colors.primary,
                unfocusedBorderColor = colors.muted,
                focusedTextColor = colors.ink,
                unfocusedTextColor = colors.ink
            )
        )
    }
}

@Composable
fun PayStripDropdownField(
    label: String,
    selectedText: String,
    options: List<String>,
    onSelect: (Int) -> Unit
) {
    val colors = LocalPayStripColors.current
    var expanded by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            style = PayStripTypography.Body,
            fontWeight = FontWeight.SemiBold,
            color = colors.ink
        )
        Box {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(role = Role.DropdownList) { expanded = true },
                shape = RoundedCornerShape(8.dp),
                color = colors.card,
                border = BorderStroke(1.dp, colors.muted)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = selectedText.ifBlank { appStr(R.string.select_option) }.locDigits(),
                        style = PayStripTypography.Body,
                        color = colors.ink,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(Icons.Rounded.ArrowDropDown, contentDescription = null, tint = colors.muted)
                }
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.background(colors.card).heightIn(max = 320.dp)
            ) {
                options.forEachIndexed { idx, option ->
                    DropdownMenuItem(
                        text = { Text(option.locDigits(), color = colors.ink) },
                        onClick = {
                            expanded = false
                            onSelect(idx)
                        }
                    )
                }
            }
        }
    }
}

/**
 * Hardware BiometricPrompt + PBKDF2 password fallback sheet for sensitive payroll actions.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppLockConfirmSheet(
    title: String,
    subtitle: String,
    confirmButtonText: String,
    appLockEnabled: Boolean = true,
    isDanger: Boolean = false,
    onVerifyPassword: (String, (Boolean) -> Unit) -> Unit = { _, cb -> cb(true) },
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalPayStripColors.current
    val context = LocalContext.current
    var showPasswordFallback by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var authError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.card
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    imageVector = if (appLockEnabled) Icons.Rounded.Fingerprint else Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    tint = if (isDanger) colors.red else colors.primary
                )
                Text(title, style = PayStripTypography.PageTitle, color = colors.ink)
            }
            Text(subtitle, style = PayStripTypography.Body, color = colors.muted)

            if (appLockEnabled && showPasswordFallback) {
                PayStripTextField(
                    label = appStr(R.string.confirm_account_password),
                    value = password,
                    onValueChange = { password = it; authError = null },
                    visualTransformation = PasswordVisualTransformation(),
                    leadingIcon = Icons.Rounded.Lock
                )
            } else if (appLockEnabled) {
                StatusNoteBanner(
                    text = appStr(R.string.app_lock_biometric_note),
                    tone = TagTone.PENDING
                )
            }

            if (authError != null) {
                StatusNoteBanner(authError!!, TagTone.BLOCKED)
            }

            val enterPwErr = appStr(R.string.enter_account_password)
            val wrongPwErr = appStr(R.string.incorrect_password)
            TactileButton(
                text = confirmButtonText,
                style = if (isDanger) TactileButtonStyle.DANGER else TactileButtonStyle.PRIMARY,
                leadingIcon = if (appLockEnabled) Icons.Rounded.Fingerprint else Icons.Rounded.Check,
                onClick = {
                    if (!appLockEnabled) {
                        onConfirm()
                    } else if (showPasswordFallback) {
                        if (password.isBlank()) {
                            authError = enterPwErr
                        } else {
                            onVerifyPassword(password) { ok ->
                                if (ok) onConfirm() else authError = wrongPwErr
                            }
                        }
                    } else {
                        val activity = BiometricAuthHelper.findFragmentActivity(context)
                        if (activity != null && BiometricAuthHelper.canUseBiometricOrDeviceCredential(activity)) {
                            BiometricAuthHelper.authenticate(
                                activity = activity,
                                title = title,
                                subtitle = subtitle,
                                onSuccess = onConfirm,
                                onFallbackPasswordNeeded = { showPasswordFallback = true },
                                onError = { authError = it }
                            )
                        } else {
                            showPasswordFallback = true
                        }
                    }
                }
            )

            if (appLockEnabled && !showPasswordFallback) {
                TextButton(
                    onClick = { showPasswordFallback = true },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text(appStr(R.string.use_password_instead), color = colors.primary, fontWeight = FontWeight.Bold)
                }
            }

            TactileButton(
                text = appStr(R.string.cancel),
                style = TactileButtonStyle.SECONDARY,
                onClick = onDismiss
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

/**
 * Floating always-visible feedback banner pinned at top of a screen container so save,
 * validation, or sync results never hide below the scroll fold.
 */
@Composable
fun FloatingFeedbackBanner(
    banner: Pair<String, TagTone>?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalPayStripColors.current
    LaunchedEffect(banner) {
        if (banner != null) {
            kotlinx.coroutines.delay(4500L)
            onDismiss()
        }
    }
    AnimatedVisibility(
        visible = banner != null,
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        if (banner != null) {
            val (msg, tone) = banner
            val accent = when (tone) {
                TagTone.READY -> colors.green
                TagTone.PENDING -> colors.amber
                TagTone.BLOCKED -> colors.red
            }
            val icon = when (tone) {
                TagTone.READY -> Icons.Rounded.CheckCircle
                TagTone.PENDING -> Icons.Rounded.Info
                TagTone.BLOCKED -> Icons.Rounded.Error
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.card,
                shadowElevation = 10.dp,
                border = BorderStroke(1.5.dp, accent)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
                    Text(
                        text = msg.locDigits(),
                        style = PayStripTypography.BodyBold,
                        color = colors.ink,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = colors.muted, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}
