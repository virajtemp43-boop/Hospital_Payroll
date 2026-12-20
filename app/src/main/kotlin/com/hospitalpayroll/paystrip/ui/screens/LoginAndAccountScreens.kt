package com.hospitalpayroll.paystrip.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hospitalpayroll.paystrip.BuildConfig
import com.hospitalpayroll.paystrip.R
import com.hospitalpayroll.paystrip.data.repository.ActionResult
import com.hospitalpayroll.paystrip.data.repository.PayrollAppSnapshot
import com.hospitalpayroll.paystrip.domain.model.*
import com.hospitalpayroll.paystrip.domain.seed.CityCareSeedData
import com.hospitalpayroll.paystrip.ui.MainViewModel
import com.hospitalpayroll.paystrip.ui.components.*
import com.hospitalpayroll.paystrip.ui.theme.LocalPayStripColors
import com.hospitalpayroll.paystrip.ui.theme.PayStripTypography
import com.hospitalpayroll.paystrip.ui.theme.appStr

/**
 * Screen 05: Real PBKDF2 Authentication & Staff Account Activation
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LoginScreen(
    viewModel: MainViewModel,
    onSignedIn: (UserRole) -> Unit,
    onStartDemo: () -> Unit = {},
    onOpenAbout: () -> Unit = {}
) {
    val colors = LocalPayStripColors.current
    var modeTab by remember { mutableIntStateOf(0) } // 0 = Sign in, 1 = Activate Staff ID
    var staffId by remember { mutableStateOf("HSP-1001") }
    var password by remember { mutableStateOf("Pass@1234") }
    var showPassword by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    val quickAccounts = listOf(
        UserRole.OPERATOR.localizedLabel() to "HSP-1001",
        localizedText("Multi-role", "મલ્ટી-રોલ") to "HSP-1027",
        UserRole.ADMIN.localizedLabel() to "HSP-1016",
        UserRole.EMPLOYEE.localizedLabel() to "HSP-1014"
    )

    val sampleAvatars = CityCareSeedData.employees.associateBy { it.department }.let { byDept ->
        listOf(
            Department.NURSING.localizedLabel() to byDept.getValue(Department.NURSING).avatar,
            Department.LABORATORY.localizedLabel() to byDept.getValue(Department.LABORATORY).avatar,
            Department.PHARMACY.localizedLabel() to byDept.getValue(Department.PHARMACY).avatar,
            appStr(R.string.accounts_label) to byDept.getValue(Department.ADMINISTRATION).avatar
        )
    }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = appStr(R.string.app_name),
                unreadNoticeCount = 0,
                showBack = false
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            HospitalSceneBanner()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                sampleAvatars.forEach { (label, av) ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        StaffAvatarCanvas(avatar = av, size = 56.dp)
                        Text(label, style = PayStripTypography.Caption, fontWeight = FontWeight.Bold, color = colors.ink)
                    }
                }
            }

            FilterTabRow(
                titles = listOf(appStr(R.string.sign_in), appStr(R.string.activate_staff_id)),
                selectedIndex = modeTab,
                onSelect = { modeTab = it; errorMsg = null }
            )

            Text(
                text = if (modeTab == 0) {
                    appStr(R.string.login_subtitle)
                } else {
                    appStr(R.string.activate_subtitle)
                },
                style = PayStripTypography.Body,
                color = colors.ink
            )

            PayStripTextField(
                label = appStr(R.string.staff_id),
                value = staffId,
                onValueChange = { staffId = it; errorMsg = null },
                placeholder = "HSP-1001",
                leadingIcon = Icons.Rounded.Badge
            )

            PayStripTextField(
                label = if (modeTab == 0) appStr(R.string.password) else appStr(R.string.create_password_hint),
                value = password,
                onValueChange = { password = it; errorMsg = null },
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                leadingIcon = Icons.Rounded.Lock,
                trailingIcon = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = if (showPassword) appStr(R.string.hide_password) else appStr(R.string.show_password),
                            tint = colors.muted
                        )
                    }
                }
            )

            if (errorMsg != null) {
                StatusNoteBanner(text = errorMsg!!, tone = TagTone.BLOCKED)
            }

            TactileButton(
                text = when {
                    busy -> appStr(R.string.signing_in)
                    modeTab == 0 -> appStr(R.string.sign_in)
                    else -> appStr(R.string.activate_and_sign_in)
                },
                enabled = !busy,
                leadingIcon = if (modeTab == 0) Icons.Rounded.Login else Icons.Rounded.PersonAdd,
                onClick = {
                    busy = true
                    val cb: (ActionResult) -> Unit = { res ->
                        busy = false
                        when (res) {
                            is ActionResult.Success -> {
                                val role = runCatching { UserRole.valueOf(res.message) }.getOrDefault(UserRole.EMPLOYEE)
                                onSignedIn(role)
                            }
                            is ActionResult.Failure -> errorMsg = res.message
                        }
                    }
                    if (modeTab == 0) {
                        viewModel.signIn(staffId, password, cb)
                    } else {
                        viewModel.activateAccount(staffId, password, cb)
                    }
                }
            )

            if (modeTab == 0) {
                Text(
                    text = appStr(R.string.quick_fill_caption),
                    style = PayStripTypography.Caption,
                    color = colors.muted
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickAccounts.forEach { (roleLabel, id) ->
                        FilterChip(
                            selected = staffId.equals(id, ignoreCase = true),
                            onClick = {
                                staffId = id
                                password = "Pass@1234"
                                errorMsg = null
                            },
                            label = { Text("$roleLabel ($id)") },
                            leadingIcon = {
                                Icon(Icons.Rounded.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        )
                    }
                }
            }

            TactileButton(
                text = localizedText("Interactive App Walkthrough (Demo)", "ઇન્ટરેક્ટિવ એપ ડેમો ટૂર"),
                style = TactileButtonStyle.SECONDARY,
                leadingIcon = Icons.Rounded.PlayCircle,
                onClick = onStartDemo
            )

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                TextButton(onClick = onOpenAbout) {
                    Icon(Icons.Rounded.Info, contentDescription = null, tint = colors.primary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(appStr(R.string.about_dev_project_ver, BuildConfig.VERSION_NAME), color = colors.primary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/**
 * Screen 06 (Phase 2 Upgraded): Profile / Multi-Role Context Switcher / Photo Preview / Registered Device Drawer
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    snapshot: PayrollAppSnapshot,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenStates: () -> Unit,
    onOpenMyPayslips: () -> Unit = {},
    onStartDemo: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
    onOpenRecognition: () -> Unit = {},
    onRoleSwitched: (UserRole) -> Unit = {},
    onSignedOut: () -> Unit
) {
    val colors = LocalPayStripColors.current
    val context = LocalContext.current
    val user = snapshot.currentUser ?: return
    val emp = remember(snapshot.employees, user.staffId) {
        snapshot.employees.firstOrNull { it.employeeId == user.staffId }
    }

    var showSignOutSheet by remember { mutableStateOf(false) }
    var showEditIdentitySheet by remember { mutableStateOf(false) }
    var showPhotoActionSheet by remember { mutableStateOf(false) }
    var pendingPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var selectedDevice by remember { mutableStateOf<RegisteredDeviceInfo?>(null) }
    var showQrSheet by remember { mutableStateOf(false) }
    var showPasswordSheet by remember { mutableStateOf(false) }

    var editName by remember(user.fullName) { mutableStateOf(user.fullName) }
    var editEmail by remember(user.email) { mutableStateOf(user.email) }
    var editPhone by remember(user.phone) { mutableStateOf(user.phone) }
    var editError by remember { mutableStateOf<String?>(null) }
    var statusBanner by remember { mutableStateOf<Pair<String, TagTone>?>(null) }

    var oldPw by remember { mutableStateOf("") }
    var newPw by remember { mutableStateOf("") }
    var confirmPw by remember { mutableStateOf("") }
    var pwError by remember { mutableStateOf<String?>(null) }

    val langs = listOf("en" to "English", "gu" to "ગુજરાતી (Gujarati)")
    val currentLangIdx = langs.indexOfFirst { it.first == snapshot.preferences.languageCode }.coerceAtLeast(0)

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) {
            pendingPhotoUri = uri
        }
    }
    val fallbackGalleryPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            pendingPhotoUri = uri
        }
    }
    val launchGalleryPicker: () -> Unit = {
        runCatching {
            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }.onFailure {
            runCatching {
                fallbackGalleryPicker.launch("image/*")
            }.onFailure { err ->
                statusBanner = (err.message ?: "Unable to open photo gallery on this device.") to TagTone.BLOCKED
            }
        }
    }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = appStr(R.string.nav_account),
                unreadNoticeCount = snapshot.noticesForCurrentUser().count { !it.isRead },
                showBack = true,
                onBack = onBack,
                onNoticesClick = onOpenNotices,
                onSettingsClick = onOpenSettings
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            HospitalIdBadge(
                hospitalName = appStr(R.string.hospital_name),
                fullName = user.fullName,
                subtitle = "${user.activeRole.localizedLabel()} • ${emp?.designation ?: "Hospital Staff"} • ${emp?.department?.localizedLabel() ?: emp?.displayDepartmentName ?: "General"}",
                staffCode = user.barcodeCode,
                barcodePayload = user.barcodeCode,
                avatar = user.avatar,
                photoPath = user.photoPath,
                onEditPhotoClick = { showPhotoActionSheet = true },
                onShowQrClick = { showQrSheet = true }
            )

            if (statusBanner != null) {
                StatusNoteBanner(statusBanner!!.first, statusBanner!!.second)
            }

            if (user.effectiveRoles.size > 1) {
                CrossSectionHeader(appStr(R.string.role_workspace_context))
                SectionBox {
                    Column(modifier = Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            appStr(R.string.assigned_roles_desc, user.rolesSummary),
                            style = PayStripTypography.Caption,
                            color = colors.muted
                        )
                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            user.effectiveRoles.sortedBy { it.ordinal }.forEach { r ->
                                FilterChip(
                                    selected = user.activeRole == r,
                                    onClick = {
                                        if (user.activeRole != r) {
                                            viewModel.switchActiveRole(r) { res ->
                                                when (res) {
                                                    is ActionResult.Success -> {
                                                        statusBanner = res.message to TagTone.READY
                                                        onRoleSwitched(r)
                                                    }
                                                    is ActionResult.Failure -> statusBanner = res.message to TagTone.BLOCKED
                                                }
                                            }
                                        }
                                    },
                                    label = { Text(r.localizedLabel()) },
                                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.primary, selectedLabelColor = colors.onPrimary)
                                )
                            }
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                TactileButton(
                    text = appStr(R.string.edit_identity),
                    style = TactileButtonStyle.SECONDARY,
                    leadingIcon = Icons.Rounded.Edit,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        editName = user.fullName
                        editEmail = user.email
                        editPhone = user.phone
                        editError = null
                        showEditIdentitySheet = true
                    }
                )
                TactileButton(
                    text = appStr(R.string.edit_photo),
                    style = TactileButtonStyle.SECONDARY,
                    leadingIcon = Icons.Rounded.PhotoCamera,
                    modifier = Modifier.weight(1f),
                    onClick = { showPhotoActionSheet = true }
                )
            }

            CrossSectionHeader(appStr(R.string.my_identity_details))
            SectionBox {
                KeyValueRow(appStr(R.string.staff_code), user.staffId, showTopDivider = false, useMonospaceValue = true)
                KeyValueRow(appStr(R.string.barcode_id), user.barcodeCode, useMonospaceValue = true)
                KeyValueRow(appStr(R.string.email), user.email.ifBlank { appStr(R.string.not_set) })
                KeyValueRow(appStr(R.string.phone), user.phone.ifBlank { appStr(R.string.not_set) })
                KeyValueRow(appStr(R.string.assigned_roles), user.rolesSummary)
            }

            CrossSectionHeader(appStr(R.string.registered_devices_count, user.registeredDevices.size))
            SectionBox {
                user.registeredDevices.forEachIndexed { idx, dev ->
                    if (idx > 0) HorizontalDivider(color = colors.line)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) { selectedDevice = dev }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (dev.isCurrentDevice) Icons.Rounded.PhoneAndroid else Icons.Rounded.Devices,
                            contentDescription = null,
                            tint = if (dev.isCurrentDevice) colors.primary else colors.muted,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = dev.shortLabel,
                                    style = PayStripTypography.BodyBold,
                                    color = colors.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                                )
                                if (dev.isCurrentDevice) {
                                    HospitalTag(appStr(R.string.this_phone), TagTone.READY)
                                }
                            }
                            Text(
                                text = dev.fullDescription,
                                style = PayStripTypography.Caption,
                                color = colors.muted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${dev.deviceId} • ${dev.lastActiveLabel}",
                                style = PayStripTypography.Caption,
                                color = colors.primary
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.Rounded.ChevronRight, contentDescription = appStr(R.string.device_details), tint = colors.muted)
                    }
                }
            }

            CrossSectionHeader(appStr(R.string.security_and_preferences))
            SectionBox {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable(role = Role.Button) { showPasswordSheet = true; pwError = null }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Password, contentDescription = null, tint = colors.primary)
                    Spacer(Modifier.width(12.dp))
                    Text(appStr(R.string.change_password), style = PayStripTypography.BodyBold, color = colors.ink, modifier = Modifier.weight(1f))
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.muted)
                }
                HorizontalDivider(color = colors.line)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Fingerprint, contentDescription = null, tint = colors.primary)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(appStr(R.string.app_lock_title), style = PayStripTypography.BodyBold, color = colors.ink)
                        Text(appStr(R.string.app_lock_sub), style = PayStripTypography.Caption, color = colors.muted)
                    }
                    Switch(
                        checked = snapshot.preferences.appLockEnabled,
                        onCheckedChange = { viewModel.toggleAppLock(it) }
                    )
                }
                HorizontalDivider(color = colors.line)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable(role = Role.Button, onClick = onOpenMyPayslips)
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.ReceiptLong, contentDescription = null, tint = colors.primary)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(appStr(R.string.payslip_history), style = PayStripTypography.BodyBold, color = colors.ink)
                        Text(localizedText("View all my current & past monthly payslips", "મારી બધી ચાલુ અને અગાઉની પેસ્લિપ જુઓ"), style = PayStripTypography.Caption, color = colors.muted)
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.muted)
                }
                HorizontalDivider(color = colors.line)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable(role = Role.Button, onClick = onOpenNotices)
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Notifications, contentDescription = null, tint = colors.primary)
                    Spacer(Modifier.width(12.dp))
                    Text(appStr(R.string.notices), style = PayStripTypography.BodyBold, color = colors.ink, modifier = Modifier.weight(1f))
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.muted)
                }
                HorizontalDivider(color = colors.line)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable(role = Role.Button, onClick = onOpenStates)
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.HelpOutline, contentDescription = null, tint = colors.primary)
                    Spacer(Modifier.width(12.dp))
                    Text(appStr(R.string.errors_offline_title), style = PayStripTypography.BodyBold, color = colors.ink, modifier = Modifier.weight(1f))
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.muted)
                }
                HorizontalDivider(color = colors.line)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable(role = Role.Button, onClick = onOpenRecognition)
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.WorkspacePremium, contentDescription = null, tint = colors.primary)
                    Spacer(Modifier.width(12.dp))
                    Text(appStr(R.string.appreciation_recognition), style = PayStripTypography.BodyBold, color = colors.ink, modifier = Modifier.weight(1f))
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.muted)
                }
                HorizontalDivider(color = colors.line)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable(role = Role.Button, onClick = onOpenAbout)
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Info, contentDescription = null, tint = colors.primary)
                    Spacer(Modifier.width(12.dp))
                    Text(appStr(R.string.about_developer), style = PayStripTypography.BodyBold, color = colors.ink, modifier = Modifier.weight(1f))
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.muted)
                }
            }

            PayStripDropdownField(
                label = appStr(R.string.language),
                selectedText = langs[currentLangIdx].second,
                options = langs.map { it.second },
                onSelect = { idx -> viewModel.setLanguage(langs[idx].first) }
            )

            TactileButton(
                text = appStr(R.string.sign_out),
                style = TactileButtonStyle.DANGER,
                leadingIcon = Icons.Rounded.Logout,
                onClick = { showSignOutSheet = true }
            )
        }
    }

    if (showPhotoActionSheet) {
        ModalBottomSheet(onDismissRequest = { showPhotoActionSheet = false }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(localizedText("Profile photo", "પ્રોફાઇલ ફોટો"), style = PayStripTypography.PageTitle, color = colors.ink)
                Text(localizedText("Choose a clear portrait photo or revert to your hospital vector avatar.", "સ્પષ્ટ પોર્ટ્રેટ ફોટો પસંદ કરો અથવા હોસ્પિટલ વેક્ટર અવતાર પર પાછા ફરો."), style = PayStripTypography.Body, color = colors.muted)
                TactileButton(appStr(R.string.choose_from_gallery), leadingIcon = Icons.Rounded.PhotoLibrary, onClick = {
                    showPhotoActionSheet = false
                    launchGalleryPicker()
                })
                if (!user.photoPath.isNullOrBlank()) {
                    TactileButton(appStr(R.string.remove_photo_avatar), style = TactileButtonStyle.DANGER, leadingIcon = Icons.Rounded.DeleteOutline, onClick = {
                        viewModel.updateOwnProfile(user.fullName, user.email, user.phone, clearPhoto = true) { res ->
                            showPhotoActionSheet = false
                            statusBanner = when (res) {
                                is ActionResult.Success -> "Photo removed; hospital avatar restored." to TagTone.READY
                                is ActionResult.Failure -> res.message to TagTone.BLOCKED
                            }
                        }
                    })
                }
                TactileButton(appStr(R.string.cancel), style = TactileButtonStyle.SECONDARY, onClick = { showPhotoActionSheet = false })
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    if (pendingPhotoUri != null) {
        val uri = pendingPhotoUri!!
        val previewBitmap = remember(uri) {
            runCatching {
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, boundsOpts) }
                if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return@runCatching null
                var sample = 1
                while (boundsOpts.outWidth / sample > 512 || boundsOpts.outHeight / sample > 512) {
                    sample *= 2
                }
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts)?.asImageBitmap() }
            }.getOrNull()
        }
        ModalBottomSheet(onDismissRequest = { pendingPhotoUri = null }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(localizedText("Preview profile photo", "પ્રોફાઇલ ફોટો પૂર્વાવલોકન"), style = PayStripTypography.PageTitle, color = colors.ink)
                if (previewBitmap != null) {
                    Surface(
                        modifier = Modifier.size(144.dp),
                        shape = CircleShape,
                        border = BorderStroke(3.dp, colors.primary)
                    ) {
                        Image(
                            bitmap = previewBitmap,
                            contentDescription = "Selected photo preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(CircleShape)
                        )
                    }
                    TactileButton(appStr(R.string.use_this_photo), leadingIcon = Icons.Rounded.Check, onClick = {
                        viewModel.updateOwnProfile(user.fullName, user.email, user.phone, pickedImageUri = uri) { res ->
                            pendingPhotoUri = null
                            statusBanner = when (res) {
                                is ActionResult.Success -> "Profile photo saved." to TagTone.READY
                                is ActionResult.Failure -> res.message to TagTone.BLOCKED
                            }
                        }
                    })
                } else {
                    StatusNoteBanner(localizedText("This image format could not be decoded. Choose another JPG or PNG photo.", "આ છબી ફોર્મેટ વાંચી શકાયું નથી. બીજો JPG અથવા PNG ફોટો પસંદ કરો."), TagTone.BLOCKED)
                }
                TactileButton(appStr(R.string.choose_another), style = TactileButtonStyle.SECONDARY, onClick = {
                    pendingPhotoUri = null
                    launchGalleryPicker()
                })
                TactileButton(appStr(R.string.cancel), style = TactileButtonStyle.SECONDARY, onClick = { pendingPhotoUri = null })
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    if (selectedDevice != null) {
        val dev = selectedDevice!!
        ModalBottomSheet(onDismissRequest = { selectedDevice = null }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(dev.shortLabel, style = PayStripTypography.PageTitle, color = colors.ink)
                SectionBox {
                    Column(Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(localizedText("Full device details", "ઉપકરણની સંપૂર્ણ વિગતો"), style = PayStripTypography.Caption, color = colors.muted)
                        Text(dev.fullDescription, style = PayStripTypography.Body, color = colors.ink)
                    }
                    KeyValueRow(appStr(R.string.device_id), dev.deviceId, useMonospaceValue = true)
                    KeyValueRow(appStr(R.string.last_active), dev.lastActiveLabel)
                }
                TactileButton(appStr(R.string.copy_device_id), style = TactileButtonStyle.SECONDARY, leadingIcon = Icons.Rounded.ContentCopy, onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("Device ID", dev.deviceId))
                    selectedDevice = null
                    statusBanner = "Copied ${dev.deviceId} to clipboard." to TagTone.READY
                })
                TactileButton(
                    text = if (dev.isCurrentDevice) localizedText("Sign out this phone", "આ ફોનથી સાઇન આઉટ કરો") else localizedText("Remove & sign out this device", "આ ઉપકરણ દૂર કરી સાઇન આઉટ કરો"),
                    style = TactileButtonStyle.DANGER,
                    onClick = {
                        val wasCurrent = dev.isCurrentDevice
                        viewModel.signOutDevice(dev.deviceId) { res ->
                            selectedDevice = null
                            if (wasCurrent) {
                                onSignedOut()
                            } else {
                                statusBanner = when (res) {
                                    is ActionResult.Success -> res.message to TagTone.READY
                                    is ActionResult.Failure -> res.message to TagTone.BLOCKED
                                }
                            }
                        }
                    }
                )
                TactileButton(appStr(R.string.close), style = TactileButtonStyle.SECONDARY, onClick = { selectedDevice = null })
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    if (showEditIdentitySheet) {
        ModalBottomSheet(onDismissRequest = { showEditIdentitySheet = false }, containerColor = colors.card) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(localizedText("Edit my identity", "મારી ઓળખ સંપાદિત કરો"), style = PayStripTypography.PageTitle, color = colors.ink)
                PayStripTextField(appStr(R.string.full_name), editName, { editName = it; editError = null }, leadingIcon = Icons.Rounded.Person)
                PayStripTextField(appStr(R.string.email), editEmail, { editEmail = it; editError = null }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), leadingIcon = Icons.Rounded.Email)
                PayStripTextField(appStr(R.string.phone), editPhone, { editPhone = it; editError = null }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), leadingIcon = Icons.Rounded.Phone)
                if (editError != null) StatusNoteBanner(editError!!, TagTone.BLOCKED)
                TactileButton(appStr(R.string.save_identity), leadingIcon = Icons.Rounded.Save, onClick = {
                    viewModel.updateOwnProfile(editName, editEmail, editPhone) { res ->
                        when (res) {
                            is ActionResult.Success -> {
                                showEditIdentitySheet = false
                                statusBanner = res.message to TagTone.READY
                            }
                            is ActionResult.Failure -> editError = res.message
                        }
                    }
                })
                if (!user.photoPath.isNullOrBlank()) {
                    TactileButton(appStr(R.string.reset_hospital_avatar), style = TactileButtonStyle.SECONDARY, onClick = {
                        viewModel.updateOwnProfile(editName, editEmail, editPhone, clearPhoto = true) { res ->
                            showEditIdentitySheet = false
                            if (res is ActionResult.Success) statusBanner = "Photo reset to hospital avatar." to TagTone.READY
                        }
                    })
                }
                TactileButton(appStr(R.string.cancel), style = TactileButtonStyle.SECONDARY, onClick = { showEditIdentitySheet = false })
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    if (showQrSheet) {
        val qrPayload = "CITYCARE|${user.staffId}|${user.role.name}|${user.barcodeCode}"
        ModalBottomSheet(onDismissRequest = { showQrSheet = false }, containerColor = colors.card) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("${user.fullName} — ${localizedText("Staff Pass", "સ્ટાફ પાસ")}", style = PayStripTypography.PageTitle, color = colors.ink)
                StaffQrCanvas(payload = qrPayload, size = 200.dp)
                Text(user.barcodeCode, style = PayStripTypography.Code, color = colors.ink)
                Text(localizedText("Scan for City Care Hospital payroll identity verification.", "સિટી કેર હોસ્પિટલ પેરોલ ઓળખ ચકાસણી માટે સ્કેન કરો."), style = PayStripTypography.Caption, color = colors.muted)
                TactileButton(appStr(R.string.close), style = TactileButtonStyle.SECONDARY, onClick = { showQrSheet = false })
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    if (showPasswordSheet) {
        ModalBottomSheet(onDismissRequest = { showPasswordSheet = false }, containerColor = colors.card) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(appStr(R.string.change_password), style = PayStripTypography.PageTitle, color = colors.ink)
                PayStripTextField(appStr(R.string.current_password), oldPw, { oldPw = it; pwError = null }, visualTransformation = PasswordVisualTransformation(), leadingIcon = Icons.Rounded.Lock)
                PayStripTextField(appStr(R.string.new_password_hint), newPw, { newPw = it; pwError = null }, visualTransformation = PasswordVisualTransformation(), leadingIcon = Icons.Rounded.LockReset)
                PayStripTextField(appStr(R.string.repeat_new_password), confirmPw, { confirmPw = it; pwError = null }, visualTransformation = PasswordVisualTransformation(), leadingIcon = Icons.Rounded.LockReset)
                if (pwError != null) StatusNoteBanner(pwError!!, TagTone.BLOCKED)
                TactileButton(appStr(R.string.update_password), onClick = {
                    viewModel.changePassword(oldPw, newPw, confirmPw) { res ->
                        when (res) {
                            is ActionResult.Success -> {
                                oldPw = ""; newPw = ""; confirmPw = ""
                                showPasswordSheet = false
                                statusBanner = res.message to TagTone.READY
                            }
                            is ActionResult.Failure -> pwError = res.message
                        }
                    }
                })
                TactileButton(appStr(R.string.cancel), style = TactileButtonStyle.SECONDARY, onClick = { showPasswordSheet = false })
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    if (showSignOutSheet) {
        ModalBottomSheet(onDismissRequest = { showSignOutSheet = false }, containerColor = colors.card) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(appStr(R.string.sign_out_question), style = PayStripTypography.PageTitle, color = colors.ink)
                Text(appStr(R.string.sign_out_desc), style = PayStripTypography.Body, color = colors.muted)
                TactileButton(
                    text = appStr(R.string.sign_out),
                    style = TactileButtonStyle.DANGER,
                    onClick = {
                        showSignOutSheet = false
                        viewModel.signOut()
                        onSignedOut()
                    }
                )
                TactileButton(appStr(R.string.stay_signed_in), style = TactileButtonStyle.SECONDARY, onClick = { showSignOutSheet = false })
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

/**
 * Screen 23: Settings
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSettingsScreen(
    snapshot: PayrollAppSnapshot,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenNotices: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenPayrollSettings: () -> Unit,
    onOpenAuditLog: () -> Unit,
    onOpenUsers: () -> Unit,
    onOpenStates: () -> Unit,
    onOpenMyPayslips: () -> Unit = {},
    onStartDemo: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
    onSignedOut: () -> Unit
) {
    val colors = LocalPayStripColors.current
    val user = snapshot.currentUser ?: return
    val prefs = snapshot.preferences
    var activeSheet by remember { mutableStateOf<String?>(null) }
    var oldPw by remember { mutableStateOf("") }
    var newPw by remember { mutableStateOf("") }
    var confirmPw by remember { mutableStateOf("") }
    var pwError by remember { mutableStateOf<String?>(null) }
    var statusBanner by remember { mutableStateOf<Pair<String, TagTone>?>(null) }

    val langs = listOf("en" to "English", "gu" to "ગુજરાતી (Gujarati)")
    val currentLangIdx = langs.indexOfFirst { it.first == prefs.languageCode }.coerceAtLeast(0)

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = appStr(R.string.settings),
                unreadNoticeCount = snapshot.noticesForCurrentUser().count { !it.isRead },
                showBack = true,
                onBack = onBack,
                onNoticesClick = onOpenNotices
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            SectionBox {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp)
                        .clickable(role = Role.Button, onClick = onOpenProfile)
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StaffAvatarCanvas(avatar = user.avatar, size = 52.dp, photoPath = user.photoPath)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(user.fullName, style = PayStripTypography.BodyBold, color = colors.ink)
                        Text(appStr(R.string.edit_profile_subtitle), style = PayStripTypography.Caption, color = colors.muted)
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.muted)
                }
            }

            CrossSectionHeader(appStr(R.string.section_notifications))
            SectionBox {
                SettingCheckRow(appStr(R.string.notif_blockers_title), appStr(R.string.notif_blockers_sub), prefs.notifyBlockers) {
                    viewModel.updateNotificationPref(blockers = it)
                }
                HorizontalDivider(color = colors.line)
                SettingCheckRow(appStr(R.string.notif_approvals_title), appStr(R.string.notif_approvals_sub), prefs.notifyApprovals) {
                    viewModel.updateNotificationPref(approvals = it)
                }
                HorizontalDivider(color = colors.line)
                SettingCheckRow(appStr(R.string.notif_payslips_title), appStr(R.string.notif_payslips_sub), prefs.notifyPayslips) {
                    viewModel.updateNotificationPref(payslips = it)
                }
            }

            CrossSectionHeader(appStr(R.string.section_security))
            SectionBox {
                SettingCheckRow(appStr(R.string.app_lock_title), appStr(R.string.app_lock_sub), prefs.appLockEnabled) {
                    viewModel.toggleAppLock(it)
                }
                HorizontalDivider(color = colors.line)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable(role = Role.Button) { activeSheet = "pw"; pwError = null }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(appStr(R.string.change_password), style = PayStripTypography.BodyBold, color = colors.ink)
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.muted)
                }
            }

            CrossSectionHeader(appStr(R.string.section_app))
            PayStripDropdownField(
                label = appStr(R.string.language),
                selectedText = langs[currentLangIdx].second,
                options = langs.map { it.second },
                onSelect = { viewModel.setLanguage(langs[it].first) }
            )
            SectionBox {
                SettingCheckRow(appStr(R.string.dark_theme_title), appStr(R.string.dark_theme_sub), prefs.darkThemeEnabled) {
                    viewModel.toggleDarkTheme(it)
                }
                HorizontalDivider(color = colors.line)
                SettingCheckRow(appStr(R.string.reduced_motion_title), appStr(R.string.reduced_motion_sub), prefs.reducedMotionOverride) {
                    viewModel.toggleReducedMotion(it)
                }
                HorizontalDivider(color = colors.line)
                SettingCheckRow(appStr(R.string.offline_mode_title), appStr(R.string.offline_mode_sub), prefs.offlineModeSimulated) {
                    viewModel.toggleOfflineMode(it)
                }
            }

            if (user.role == UserRole.OPERATOR || user.role == UserRole.ADMIN) {
                CrossSectionHeader(appStr(R.string.section_payroll_admin))
                SectionBox {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clickable(role = Role.Button, onClick = onOpenPayrollSettings)
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(appStr(R.string.payroll_settings), style = PayStripTypography.BodyBold, color = colors.ink)
                            Text(appStr(R.string.payroll_settings_sub), style = PayStripTypography.Caption, color = colors.muted)
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.muted)
                    }
                    HorizontalDivider(color = colors.line)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clickable(role = Role.Button, onClick = onOpenAuditLog)
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(appStr(R.string.audit_log), style = PayStripTypography.BodyBold, color = colors.ink)
                            Text(appStr(R.string.audit_log_sub), style = PayStripTypography.Caption, color = colors.muted)
                        }
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.muted)
                    }
                    if (user.role == UserRole.ADMIN) {
                        HorizontalDivider(color = colors.line)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .clickable(role = Role.Button, onClick = onOpenUsers)
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(appStr(R.string.users_and_roles), style = PayStripTypography.BodyBold, color = colors.ink)
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.muted)
                        }
                    }
                }
            }

            CrossSectionHeader(appStr(R.string.section_help_db))
            SectionBox {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable(role = Role.Button, onClick = onStartDemo)
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.PlayCircle, contentDescription = null, tint = colors.primary)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(localizedText("Interactive App Walkthrough", "ઇન્ટરેક્ટિવ એપ ડેમો"), style = PayStripTypography.BodyBold, color = colors.ink)
                            Text(localizedText("Step-by-step spotlight guide from Add Staff to Paid Slip", "કર્મચારી ઉમેરવાથી પેસ્લિપ PAID સુધીનો સ્ટેપ-બાય-સ્ટેપ ગાઇડ"), style = PayStripTypography.Caption, color = colors.muted)
                        }
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.muted)
                }
                HorizontalDivider(color = colors.line)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable(role = Role.Button, onClick = onOpenStates)
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(appStr(R.string.errors_offline_title), style = PayStripTypography.BodyBold, color = colors.ink)
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.muted)
                }
                HorizontalDivider(color = colors.line)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable(role = Role.Button, onClick = onOpenAbout)
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(appStr(R.string.about_dev_project), style = PayStripTypography.BodyBold, color = colors.ink)
                        Text("Viraj Garach • Atmiya University", style = PayStripTypography.Caption, color = colors.muted)
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.muted)
                }
            }

            if (statusBanner != null) {
                StatusNoteBanner(statusBanner!!.first, statusBanner!!.second)
            }

            TactileButton(
                text = appStr(R.string.sign_out),
                style = TactileButtonStyle.DANGER,
                leadingIcon = Icons.Rounded.Logout,
                onClick = { activeSheet = "signout" }
            )
        }
    }

    if (activeSheet != null) {
        ModalBottomSheet(onDismissRequest = { activeSheet = null }, containerColor = colors.card) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (activeSheet) {
                    "pw" -> {
                        Text(appStr(R.string.change_password), style = PayStripTypography.PageTitle, color = colors.ink)
                        PayStripTextField(appStr(R.string.current_password), oldPw, { oldPw = it; pwError = null }, visualTransformation = PasswordVisualTransformation())
                        PayStripTextField(appStr(R.string.new_password), newPw, { newPw = it; pwError = null }, visualTransformation = PasswordVisualTransformation())
                        PayStripTextField(appStr(R.string.repeat_new_password), confirmPw, { confirmPw = it; pwError = null }, visualTransformation = PasswordVisualTransformation())
                        if (pwError != null) StatusNoteBanner(pwError!!, TagTone.BLOCKED)
                        TactileButton(appStr(R.string.change_password), onClick = {
                            viewModel.changePassword(oldPw, newPw, confirmPw) { res ->
                                when (res) {
                                    is ActionResult.Success -> {
                                        oldPw = ""; newPw = ""; confirmPw = ""
                                        activeSheet = null
                                        statusBanner = res.message to TagTone.READY
                                    }
                                    is ActionResult.Failure -> pwError = res.message
                                }
                            }
                        })
                        TactileButton(appStr(R.string.cancel), style = TactileButtonStyle.SECONDARY, onClick = { activeSheet = null })
                    }
                    "about" -> {
                        Text(appStr(R.string.about_dev_project), style = PayStripTypography.PageTitle, color = colors.ink)
                        Text(
                            "The Pay Strip v2.0 — Hospital Employee Payroll Management System. Uses AES-encrypted MongoDB Realm offline storage, Android Keystore, PBKDF2 authentication, BiometricPrompt, and ZXing barcodes.",
                            style = PayStripTypography.Body,
                            color = colors.muted
                        )
                        TactileButton(appStr(R.string.close), style = TactileButtonStyle.SECONDARY, onClick = { activeSheet = null })
                    }
                    "signout" -> {
                        Text(appStr(R.string.sign_out_question), style = PayStripTypography.PageTitle, color = colors.ink)
                        Text(appStr(R.string.sign_out_desc), style = PayStripTypography.Body, color = colors.muted)
                        TactileButton(appStr(R.string.sign_out), style = TactileButtonStyle.DANGER, onClick = {
                            activeSheet = null
                            viewModel.signOut()
                            onSignedOut()
                        })
                        TactileButton(appStr(R.string.stay_signed_in), style = TactileButtonStyle.SECONDARY, onClick = { activeSheet = null })
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun SettingCheckRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = LocalPayStripColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = PayStripTypography.BodyBold, color = colors.ink)
            Text(subtitle, style = PayStripTypography.Caption, color = colors.muted)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/**
 * Screen 20: Notices
 */
@Composable
fun NoticesScreen(
    snapshot: PayrollAppSnapshot,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onNavigateTarget: (String) -> Unit
) {
    val colors = LocalPayStripColors.current
    val staffId = snapshot.currentUser?.staffId
    val visibleNotices = remember(snapshot) { snapshot.noticesForCurrentUser() }
    val actionNeeded = visibleNotices.filter { it.isActionNeeded || it.priority != NoticePriority.NORMAL }
    val infoNotices = visibleNotices.filterNot { it.isActionNeeded || it.priority != NoticePriority.NORMAL }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = appStr(R.string.notices),
                unreadNoticeCount = visibleNotices.count { !it.isRead },
                showBack = true,
                onBack = onBack,
                onSettingsClick = onOpenSettings
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (visibleNotices.isEmpty()) {
                StatusNoteBanner(appStr(R.string.no_active_notices), TagTone.READY)
            }

            if (actionNeeded.isNotEmpty()) {
                CrossSectionHeader(appStr(R.string.section_action_notices))
                SectionBox {
                    actionNeeded.forEachIndexed { idx, notice ->
                        if (idx > 0) HorizontalDivider(color = colors.line)
                        val isAcked = staffId != null && staffId in notice.acknowledgedByStaffIds
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.Button) {
                                    viewModel.markNoticeRead(notice.id)
                                    if (notice.targetRoute.isNotBlank() && notice.targetRoute != "notices") {
                                        onNavigateTarget(notice.targetRoute)
                                    }
                                }
                                .padding(vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (!notice.isRead) "● ${notice.title}" else notice.title,
                                        style = PayStripTypography.BodyBold,
                                        color = colors.ink
                                    )
                                    Text(
                                        text = "${notice.audienceTarget} • ${notice.publishDateIso}${notice.expiresDateIso?.let { " (Exp $it)" } ?: ""}",
                                        style = PayStripTypography.Caption,
                                        color = if (notice.isRead) colors.muted else colors.primary
                                    )
                                }
                                val tone = when {
                                    notice.isRead -> TagTone.READY
                                    notice.statusTag == "Blocked" || notice.priority == NoticePriority.URGENT -> TagTone.BLOCKED
                                    else -> TagTone.PENDING
                                }
                                HospitalTag(if (notice.isRead) appStr(R.string.tag_read) else (notice.statusTag ?: notice.priority.displayName), tone)
                            }
                            Text(notice.body.ifBlank { notice.subtitle }, style = PayStripTypography.Body, color = colors.muted)
                            if (notice.requiresAck) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    if (isAcked) {
                                        HospitalTag(appStr(R.string.tag_acknowledged), TagTone.READY)
                                    } else {
                                        TextButton(onClick = {
                                            viewModel.markNoticeRead(notice.id)
                                            viewModel.acknowledgeNotice(notice.id) {}
                                        }) {
                                            Text(appStr(R.string.acknowledge), fontWeight = FontWeight.Bold, color = colors.primary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (infoNotices.isNotEmpty()) {
                CrossSectionHeader(appStr(R.string.section_information))
                SectionBox {
                    infoNotices.forEachIndexed { idx, notice ->
                        if (idx > 0) HorizontalDivider(color = colors.line)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .clickable(role = Role.Button) {
                                    viewModel.markNoticeRead(notice.id)
                                    if (notice.targetRoute.isNotBlank() && notice.targetRoute != "notices") {
                                        onNavigateTarget(notice.targetRoute)
                                    }
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(notice.title, style = PayStripTypography.BodyBold, color = colors.ink)
                                Text(notice.subtitle, style = PayStripTypography.Caption, color = colors.muted)
                            }
                            Text(
                                text = if (notice.isRead) appStr(R.string.tag_read) else appStr(R.string.tag_new),
                                style = PayStripTypography.BodyBold,
                                color = if (notice.isRead) colors.muted else colors.primary
                            )
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TactileButton(
                    text = appStr(R.string.mark_all_read),
                    style = TactileButtonStyle.SECONDARY,
                    leadingIcon = Icons.Rounded.DoneAll,
                    enabled = visibleNotices.any { !it.isRead },
                    modifier = Modifier.weight(1f),
                    onClick = { viewModel.markAllNoticesRead() }
                )
                TactileButton(
                    text = appStr(R.string.clear_read),
                    style = TactileButtonStyle.SECONDARY,
                    leadingIcon = Icons.Rounded.ClearAll,
                    enabled = visibleNotices.any { it.isRead },
                    modifier = Modifier.weight(1f),
                    onClick = { viewModel.clearReadNotices() }
                )
            }

            HospitalSceneBanner()
        }
    }
}

/**
 * Screen 07: Offline and errors
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfflineAndErrorsScreen(
    snapshot: PayrollAppSnapshot,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = LocalPayStripColors.current
    val isGu = com.hospitalpayroll.paystrip.ui.theme.LocalLanguageCode.current == "gu"
    val statesCatalog = remember(isGu) {
        if (isGu) {
            listOf(
                Triple("ઓફલાઇન", "ડ્રાફ્ટ એન્ક્રિપ્ટેડ Realm DB માં રહેશે. મંજૂરી માટે ઇન્ટરનેટ જરૂરી છે.", "ફરી પ્રયાસ કરો"),
                Triple("સિંક થઈ રહ્યું છે", "ડ્રાફ્ટ ફેરફારો અપલોડ થઈ રહ્યા છે.", "રાહ જુઓ"),
                Triple("સિંક પૂર્ણ", "બધા ફેરફારો સાચવવામાં આવ્યા છે.", "આગળ વધો"),
                Triple("સિંક નિષ્ફળ", "ફેરફારો હજી આ ફોનમાં સુરક્ષિત છે.", "ફરી સિંક કરો"),
                Triple("ચકાસણી નિષ્ફળ", "કેટલાક ફીલ્ડ સુધારવાની જરૂર છે.", "ફીલ્ડ બતાવો"),
                Triple("ખાલી સૂચિ", "હજુ સુધી કોઈ રેકોર્ડ નથી.", "રેકોર્ડ ઉમેરો"),
                Triple("કોઈ પેરોલ રન નથી", "આ સમયગાળા માટે કોઈ રન નથી.", "રન બનાવો"),
                Triple("કોઈ શોધ પરિણામ નથી", "કંઈ મેળ ખાતું નથી.", "ફિલ્ટર સાફ કરો"),
                Triple("આયાત નકારાઈ", "ફાઇલ પ્રકાર અથવા કૉલમ ખોટા છે.", "બીજી ફાઇલ પસંદ કરો"),
                Triple("આંશિક આયાત", "માન્ય હરોળ ઉમેરાઈ, અમાન્ય હરોળ બાદ રખાઈ.", "ભૂલ રિપોર્ટ જુઓ"),
                Triple("પરવાનગી નકારાઈ", "તમારી ભૂમિકા આ ખોલી શકતી નથી.", "એડમિનિસ્ટ્રેટરને પૂછો"),
                Triple("સત્ર સમાપ્ત", "ફરી સાઇન ઇન કરો. કંઈ મંજૂર થયું નથી.", "સાઇન ઇન કરો"),
                Triple("ગણતરી નિષ્ફળ", "કોઈ કુલ રકમ બદલાઈ નથી.", "ફરી ગણતરી કરો"),
                Triple("કંઈક ખોટું થયું", "તમારી નોંધ સાચવેલી છે.", "ફરી પ્રયાસ કરો")
            )
        } else {
            listOf(
                Triple("Offline", "Drafts stay in encrypted Realm DB. Approval needs a connection.", "Try again"),
                Triple("Syncing", "Draft changes are uploading.", "Wait"),
                Triple("Sync complete", "All changes are saved.", "Continue"),
                Triple("Sync failed", "Changes are still on this phone.", "Retry sync"),
                Triple("Validation failed", "Some fields need correcting.", "Show fields"),
                Triple("Empty list", "There are no records yet.", "Add a record"),
                Triple("No payroll run", "No run exists for this period.", "Create a run"),
                Triple("No search results", "Nothing matches.", "Clear filters"),
                Triple("Import rejected", "The file type or columns are wrong.", "Choose another file"),
                Triple("Partial import", "Accepted rows added, rejected rows excluded.", "See the error report"),
                Triple("Permission denied", "Your role cannot open this.", "Ask an administrator"),
                Triple("Session expired", "Sign in again. Nothing was approved.", "Sign in"),
                Triple("Calculation failed", "No totals were changed.", "Calculate again"),
                Triple("Something went wrong", "Your entry was kept.", "Try again")
            )
        }
    }
    var selectedItem by remember { mutableStateOf<Triple<String, String, String>?>(null) }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = appStr(R.string.errors_and_states),
                unreadNoticeCount = snapshot.noticesForCurrentUser().count { !it.isRead },
                showBack = true,
                onBack = onBack,
                onNoticesClick = onOpenNotices,
                onSettingsClick = onOpenSettings
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            SectionBox {
                SettingCheckRow(
                    title = appStr(R.string.simulate_offline_title),
                    subtitle = appStr(R.string.simulate_offline_sub),
                    checked = snapshot.preferences.offlineModeSimulated,
                    onCheckedChange = { viewModel.toggleOfflineMode(it) }
                )
            }

            Text(
                text = appStr(R.string.states_intro),
                style = PayStripTypography.Body,
                color = colors.ink
            )

            SectionBox {
                statesCatalog.forEachIndexed { idx, item ->
                    if (idx > 0) HorizontalDivider(color = colors.line)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clickable(role = Role.Button) { selectedItem = item }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(item.first, style = PayStripTypography.BodyBold, color = colors.ink)
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.muted)
                    }
                }
            }
        }
    }

    if (selectedItem != null) {
        ModalBottomSheet(onDismissRequest = { selectedItem = null }, containerColor = colors.card) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(selectedItem!!.first, style = PayStripTypography.PageTitle, color = colors.ink)
                Text(selectedItem!!.second, style = PayStripTypography.Body, color = colors.ink)
                Text(appStr(R.string.next_action_fmt, selectedItem!!.third), style = PayStripTypography.BodyBold, color = colors.primary)
                TactileButton(appStr(R.string.close), style = TactileButtonStyle.PRIMARY, onClick = { selectedItem = null })
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}
