package com.hospitalpayroll.paystrip.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hospitalpayroll.paystrip.R
import com.hospitalpayroll.paystrip.data.repository.ActionResult
import com.hospitalpayroll.paystrip.data.repository.PayrollAppSnapshot
import com.hospitalpayroll.paystrip.domain.model.*
import com.hospitalpayroll.paystrip.domain.seed.CityCareSeedData
import com.hospitalpayroll.paystrip.ui.MainViewModel
import com.hospitalpayroll.paystrip.ui.components.*
import com.hospitalpayroll.paystrip.ui.theme.LocalPayStripColors
import com.hospitalpayroll.paystrip.ui.theme.PayStripTypography

/**
 * Screen 05: Real PBKDF2 Authentication & Staff Account Activation
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LoginScreen(
    viewModel: MainViewModel,
    onSignedIn: (UserRole) -> Unit
) {
    val colors = LocalPayStripColors.current
    var modeTab by remember { mutableIntStateOf(0) } // 0 = Sign in, 1 = Activate Staff ID
    var staffId by remember { mutableStateOf("HSP-1001") }
    var password by remember { mutableStateOf("Pass@1234") }
    var showPassword by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    val quickAccounts = listOf(
        "Operator" to "HSP-1001",
        "Approver" to "HSP-1004",
        "Admin" to "HSP-1016",
        "Employee" to "HSP-1014"
    )

    val sampleAvatars = remember {
        val byDept = CityCareSeedData.employees.associateBy { it.department }
        listOf(
            Department.NURSING.displayName to byDept.getValue(Department.NURSING).avatar,
            Department.LABORATORY.displayName to byDept.getValue(Department.LABORATORY).avatar,
            Department.PHARMACY.displayName to byDept.getValue(Department.PHARMACY).avatar,
            "Accounts" to byDept.getValue(Department.ADMINISTRATION).avatar
        )
    }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = stringResource(R.string.app_name),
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
                titles = listOf("Sign in", "Activate Staff ID"),
                selectedIndex = modeTab,
                onSelect = { modeTab = it; errorMsg = null }
            )

            Text(
                text = if (modeTab == 0) {
                    "City Care Hospital payroll sign-in (PBKDF2 + Keystore secured)."
                } else {
                    "First-time staff activation for any hospital employee ID (HSP-1001..HSP-1048)."
                },
                style = PayStripTypography.Body,
                color = colors.ink
            )

            PayStripTextField(
                label = stringResource(R.string.staff_id),
                value = staffId,
                onValueChange = { staffId = it; errorMsg = null },
                placeholder = "HSP-1001",
                leadingIcon = Icons.Rounded.Badge
            )

            PayStripTextField(
                label = if (modeTab == 0) stringResource(R.string.password) else "Create password (8+ chars, letter + number)",
                value = password,
                onValueChange = { password = it; errorMsg = null },
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                leadingIcon = Icons.Rounded.Lock,
                trailingIcon = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = if (showPassword) stringResource(R.string.hide_password) else stringResource(R.string.show_password),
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
                    busy -> stringResource(R.string.signing_in)
                    modeTab == 0 -> stringResource(R.string.sign_in)
                    else -> "Activate and sign in"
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
                    text = "Quick-fill demo staff IDs (default password: Pass@1234):",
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
        }
    }
}

/**
 * Screen 06: Upgraded Profile / Editable Identity + Photo + Barcode + QR Pass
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
    onOpenAboutDeveloper: () -> Unit = {},
    onSignedOut: () -> Unit
) {
    val colors = LocalPayStripColors.current
    val user = snapshot.currentUser ?: return
    val emp = remember(snapshot.employees, user.staffId) {
        snapshot.employees.firstOrNull { it.employeeId == user.staffId }
    }

    var showSignOutSheet by remember { mutableStateOf(false) }
    var showDeviceSheet by remember { mutableStateOf(false) }
    var showEditIdentitySheet by remember { mutableStateOf(false) }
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
            viewModel.updateOwnProfile(
                fullName = user.fullName,
                email = user.email,
                phone = user.phone,
                pickedImageUri = uri
            ) { res ->
                statusBanner = when (res) {
                    is ActionResult.Success -> "Profile photo updated." to TagTone.READY
                    is ActionResult.Failure -> res.message to TagTone.BLOCKED
                }
            }
        }
    }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = stringResource(R.string.nav_account),
                unreadNoticeCount = snapshot.notices.count { !it.isRead },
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
                hospitalName = stringResource(R.string.hospital_name),
                fullName = user.fullName,
                subtitle = "${user.role.label} • ${emp?.designation ?: "Hospital Staff"} • ${emp?.department?.displayName ?: "General"}",
                staffCode = user.barcodeCode,
                barcodePayload = user.barcodeCode,
                avatar = user.avatar,
                photoPath = user.photoPath,
                onEditPhotoClick = {
                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onShowQrClick = { showQrSheet = true }
            )

            if (statusBanner != null) {
                StatusNoteBanner(statusBanner!!.first, statusBanner!!.second)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                TactileButton(
                    text = "Edit identity",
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
                    text = "Edit photo",
                    style = TactileButtonStyle.SECONDARY,
                    leadingIcon = Icons.Rounded.PhotoCamera,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                )
            }

            if (!user.photoPath.isNullOrBlank()) {
                TactileButton(
                    text = "Remove photo, use hospital avatar",
                    style = TactileButtonStyle.SECONDARY,
                    leadingIcon = Icons.Rounded.HideImage,
                    onClick = {
                        viewModel.updateOwnProfile(user.fullName, user.email, user.phone, clearPhoto = true) { res ->
                            statusBanner = when (res) {
                                is ActionResult.Success -> "Photo removed; hospital avatar restored." to TagTone.READY
                                is ActionResult.Failure -> res.message to TagTone.BLOCKED
                            }
                        }
                    }
                )
            }

            CrossSectionHeader("My identity details")
            SectionBox {
                KeyValueRow("Staff code", user.staffId, showTopDivider = false, useMonospaceValue = true)
                KeyValueRow("Barcode ID", user.barcodeCode, useMonospaceValue = true)
                KeyValueRow("Email", user.email.ifBlank { "Not set" })
                KeyValueRow("Phone", user.phone.ifBlank { "Not set" })
            }

            CrossSectionHeader("Registered devices")
            SectionBox {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button) { showDeviceSheet = true }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, tint = colors.primary)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(user.deviceLabel, style = PayStripTypography.BodyBold, color = colors.ink)
                        Text("Device ID: ${snapshot.deviceId} • Active now", style = PayStripTypography.Caption, color = colors.muted)
                    }
                    HospitalTag("This phone", TagTone.READY)
                }
            }

            CrossSectionHeader("Security and preferences")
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
                    Text("Change password", style = PayStripTypography.BodyBold, color = colors.ink, modifier = Modifier.weight(1f))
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
                        Text("App lock", style = PayStripTypography.BodyBold, color = colors.ink)
                        Text("Biometric or device PIN before salary actions", style = PayStripTypography.Caption, color = colors.muted)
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
                        .clickable(role = Role.Button, onClick = onOpenNotices)
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Notifications, contentDescription = null, tint = colors.primary)
                    Spacer(Modifier.width(12.dp))
                    Text("Notices", style = PayStripTypography.BodyBold, color = colors.ink, modifier = Modifier.weight(1f))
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
                    Text("Help with errors and offline use", style = PayStripTypography.BodyBold, color = colors.ink, modifier = Modifier.weight(1f))
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.muted)
                }
                HorizontalDivider(color = colors.line)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable(role = Role.Button, onClick = onOpenAboutDeveloper)
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Info, contentDescription = null, tint = colors.primary)
                    Spacer(Modifier.width(12.dp))
                    Text("About the developer", style = PayStripTypography.BodyBold, color = colors.ink, modifier = Modifier.weight(1f))
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.muted)
                }
            }

            PayStripDropdownField(
                label = "Language",
                selectedText = langs[currentLangIdx].second,
                options = langs.map { it.second },
                onSelect = { idx -> viewModel.setLanguage(langs[idx].first) }
            )

            TactileButton(
                text = "Sign out",
                style = TactileButtonStyle.DANGER,
                leadingIcon = Icons.Rounded.Logout,
                onClick = { showSignOutSheet = true }
            )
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
                Text("Edit my identity", style = PayStripTypography.PageTitle, color = colors.ink)
                PayStripTextField("Full name", editName, { editName = it; editError = null }, leadingIcon = Icons.Rounded.Person)
                PayStripTextField("Email", editEmail, { editEmail = it; editError = null }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), leadingIcon = Icons.Rounded.Email)
                PayStripTextField("Phone", editPhone, { editPhone = it; editError = null }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), leadingIcon = Icons.Rounded.Phone)
                if (editError != null) StatusNoteBanner(editError!!, TagTone.BLOCKED)
                TactileButton("Save identity", leadingIcon = Icons.Rounded.Save, onClick = {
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
                    TactileButton("Reset to hospital avatar", style = TactileButtonStyle.SECONDARY, onClick = {
                        viewModel.updateOwnProfile(editName, editEmail, editPhone, clearPhoto = true) { res ->
                            showEditIdentitySheet = false
                            if (res is ActionResult.Success) statusBanner = "Photo reset to hospital avatar." to TagTone.READY
                        }
                    })
                }
                TactileButton("Cancel", style = TactileButtonStyle.SECONDARY, onClick = { showEditIdentitySheet = false })
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    if (showDeviceSheet) {
        ModalBottomSheet(onDismissRequest = { showDeviceSheet = false }, containerColor = colors.card) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(user.deviceLabel, style = PayStripTypography.PageTitle, color = colors.ink)
                SectionBox {
                    KeyValueRow("Device ID", snapshot.deviceId, showTopDivider = false, useMonospaceValue = true)
                    KeyValueRow("Account", "${user.fullName} (${user.staffId})")
                    KeyValueRow("Session status", "Active now")
                }
                TactileButton(
                    text = "Sign out this device",
                    style = TactileButtonStyle.DANGER,
                    onClick = {
                        showDeviceSheet = false
                        viewModel.signOut()
                        onSignedOut()
                    }
                )
                TactileButton("Close", style = TactileButtonStyle.SECONDARY, onClick = { showDeviceSheet = false })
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
                Text("${user.fullName} — Staff Pass", style = PayStripTypography.PageTitle, color = colors.ink)
                StaffQrCanvas(payload = qrPayload, size = 200.dp)
                Text(user.barcodeCode, style = PayStripTypography.Code, color = colors.ink)
                Text("Scan for City Care Hospital payroll identity verification.", style = PayStripTypography.Caption, color = colors.muted)
                TactileButton("Close", style = TactileButtonStyle.SECONDARY, onClick = { showQrSheet = false })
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
                Text("Change password", style = PayStripTypography.PageTitle, color = colors.ink)
                PayStripTextField("Current password", oldPw, { oldPw = it; pwError = null }, visualTransformation = PasswordVisualTransformation(), leadingIcon = Icons.Rounded.Lock)
                PayStripTextField("New password (8+ chars, letter + digit)", newPw, { newPw = it; pwError = null }, visualTransformation = PasswordVisualTransformation(), leadingIcon = Icons.Rounded.LockReset)
                PayStripTextField("Repeat new password", confirmPw, { confirmPw = it; pwError = null }, visualTransformation = PasswordVisualTransformation(), leadingIcon = Icons.Rounded.LockReset)
                if (pwError != null) StatusNoteBanner(pwError!!, TagTone.BLOCKED)
                TactileButton("Update password", onClick = {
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
                TactileButton("Cancel", style = TactileButtonStyle.SECONDARY, onClick = { showPasswordSheet = false })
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
                Text("Sign out?", style = PayStripTypography.PageTitle, color = colors.ink)
                Text("Unsynced drafts stay in your encrypted local database.", style = PayStripTypography.Body, color = colors.muted)
                TactileButton(
                    text = "Sign out",
                    style = TactileButtonStyle.DANGER,
                    onClick = {
                        showSignOutSheet = false
                        viewModel.signOut()
                        onSignedOut()
                    }
                )
                TactileButton("Stay signed in", style = TactileButtonStyle.SECONDARY, onClick = { showSignOutSheet = false })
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
    onOpenAboutDeveloper: () -> Unit = {},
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
                title = stringResource(R.string.settings),
                unreadNoticeCount = snapshot.notices.count { !it.isRead },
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
                        Text("Edit profile, photo & staff barcode", style = PayStripTypography.Caption, color = colors.muted)
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.muted)
                }
            }

            CrossSectionHeader("Notifications")
            SectionBox {
                SettingCheckRow("Payroll blockers", "When someone cannot be paid", prefs.notifyBlockers) {
                    viewModel.updateNotificationPref(blockers = it)
                }
                HorizontalDivider(color = colors.line)
                SettingCheckRow("Approval requests", "When a run needs a decision", prefs.notifyApprovals) {
                    viewModel.updateNotificationPref(approvals = it)
                }
                HorizontalDivider(color = colors.line)
                SettingCheckRow("Payslip ready", "When a payslip is published", prefs.notifyPayslips) {
                    viewModel.updateNotificationPref(payslips = it)
                }
            }

            CrossSectionHeader("Security")
            SectionBox {
                SettingCheckRow("App lock", "Biometric / device PIN before salary details", prefs.appLockEnabled) {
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
                    Text("Change password", style = PayStripTypography.BodyBold, color = colors.ink)
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.muted)
                }
            }

            CrossSectionHeader("App")
            PayStripDropdownField(
                label = "Language",
                selectedText = langs[currentLangIdx].second,
                options = langs.map { it.second },
                onSelect = { viewModel.setLanguage(langs[it].first) }
            )
            SectionBox {
                SettingCheckRow("Dark theme", "High-contrast dark hospital palette", prefs.darkThemeEnabled) {
                    viewModel.toggleDarkTheme(it)
                }
                HorizontalDivider(color = colors.line)
                SettingCheckRow("Offline mode (test)", "Queue drafts in Realm DB & block approval", prefs.offlineModeSimulated) {
                    viewModel.toggleOfflineMode(it)
                }
            }

            if (user.role == UserRole.OPERATOR || user.role == UserRole.ADMIN) {
                CrossSectionHeader("Payroll administration")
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
                            Text("Payroll settings", style = PayStripTypography.BodyBold, color = colors.ink)
                            Text("Periods, rules, approval", style = PayStripTypography.Caption, color = colors.muted)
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
                            Text("Audit log", style = PayStripTypography.BodyBold, color = colors.ink)
                            Text("Who changed what", style = PayStripTypography.Caption, color = colors.muted)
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
                            Text("Users and roles", style = PayStripTypography.BodyBold, color = colors.ink)
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.muted)
                        }
                    }
                }
            }

            CrossSectionHeader("Help & database")
            SectionBox {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable(role = Role.Button, onClick = onOpenStates)
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Errors and offline use", style = PayStripTypography.BodyBold, color = colors.ink)
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.muted)
                }
                HorizontalDivider(color = colors.line)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable(role = Role.Button) { activeSheet = "about" }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("About The Pay Strip", style = PayStripTypography.BodyBold, color = colors.ink)
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.muted)
                }
                HorizontalDivider(color = colors.line)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable(role = Role.Button, onClick = onOpenAboutDeveloper)
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("About the developer", style = PayStripTypography.BodyBold, color = colors.ink)
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.muted)
                }
            }

            if (statusBanner != null) {
                StatusNoteBanner(statusBanner!!.first, statusBanner!!.second)
            }

            TactileButton(
                text = "Sign out",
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
                        Text("Change password", style = PayStripTypography.PageTitle, color = colors.ink)
                        PayStripTextField("Current password", oldPw, { oldPw = it; pwError = null }, visualTransformation = PasswordVisualTransformation())
                        PayStripTextField("New password", newPw, { newPw = it; pwError = null }, visualTransformation = PasswordVisualTransformation())
                        PayStripTextField("Repeat new password", confirmPw, { confirmPw = it; pwError = null }, visualTransformation = PasswordVisualTransformation())
                        if (pwError != null) StatusNoteBanner(pwError!!, TagTone.BLOCKED)
                        TactileButton("Change password", onClick = {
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
                        TactileButton("Cancel", style = TactileButtonStyle.SECONDARY, onClick = { activeSheet = null })
                    }
                    "about" -> {
                        Text("About The Pay Strip", style = PayStripTypography.PageTitle, color = colors.ink)
                        Text(
                            "The Pay Strip v2.0 — Hospital Employee Payroll Management System. Uses AES-encrypted MongoDB Realm offline storage, Android Keystore, PBKDF2 authentication, BiometricPrompt, and ZXing barcodes.",
                            style = PayStripTypography.Body,
                            color = colors.muted
                        )
                        TactileButton("Close", style = TactileButtonStyle.SECONDARY, onClick = { activeSheet = null })
                    }
                    "signout" -> {
                        Text("Sign out?", style = PayStripTypography.PageTitle, color = colors.ink)
                        Text("Unsynced drafts stay in your encrypted local Realm DB.", style = PayStripTypography.Body, color = colors.muted)
                        TactileButton("Sign out", style = TactileButtonStyle.DANGER, onClick = {
                            activeSheet = null
                            viewModel.signOut()
                            onSignedOut()
                        })
                        TactileButton("Stay signed in", style = TactileButtonStyle.SECONDARY, onClick = { activeSheet = null })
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
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoticesScreen(
    snapshot: PayrollAppSnapshot,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onNavigateTarget: (String) -> Unit
) {
    val colors = LocalPayStripColors.current
    val role = snapshot.currentUser?.role
    val actionNeeded = snapshot.notices.filter { it.isActionNeeded }
    val infoNotices = snapshot.notices.filter { !it.isActionNeeded }
    var selectedNotice by remember { mutableStateOf<AppNoticeRecord?>(null) }
    var banner by remember { mutableStateOf<Pair<String, TagTone>?>(null) }

    fun canOpenTarget(target: String): Boolean = when (target) {
        "exceptions", "preview" -> role == UserRole.OPERATOR || role == UserRole.APPROVER
        "users" -> role == UserRole.ADMIN
        "my_payslips", "calendar" -> role != null
        else -> false
    }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = stringResource(R.string.notices),
                unreadNoticeCount = snapshot.notices.count { !it.isRead },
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
            if (banner != null) StatusNoteBanner(banner!!.first, banner!!.second)

            if (actionNeeded.isNotEmpty()) {
                CrossSectionHeader("Action needed")
                SectionBox {
                    actionNeeded.forEachIndexed { idx, notice ->
                        if (idx > 0) HorizontalDivider(color = colors.line)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .clickable(role = Role.Button) { selectedNotice = notice }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(notice.title, style = PayStripTypography.BodyBold, color = colors.ink)
                                Text(notice.subtitle, style = PayStripTypography.Caption, color = colors.muted)
                            }
                            when {
                                notice.acknowledged -> HospitalTag("Confirmed", TagTone.READY)
                                notice.statusTag == "Blocked" || notice.priority == NoticePriority.URGENT -> HospitalTag(notice.statusTag ?: "Urgent", TagTone.BLOCKED)
                                notice.statusTag == "Pending" || notice.priority == NoticePriority.IMPORTANT -> HospitalTag(notice.statusTag ?: "Important", TagTone.PENDING)
                                else -> Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.muted)
                            }
                        }
                    }
                }
            }

            if (infoNotices.isNotEmpty()) {
                CrossSectionHeader("Information")
                SectionBox {
                    infoNotices.forEachIndexed { idx, notice ->
                        if (idx > 0) HorizontalDivider(color = colors.line)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .clickable(role = Role.Button) { selectedNotice = notice }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(notice.title, style = PayStripTypography.BodyBold, color = colors.ink)
                                Text(notice.subtitle, style = PayStripTypography.Caption, color = colors.muted)
                            }
                            if (notice.acknowledged) {
                                HospitalTag("Confirmed", TagTone.READY)
                            } else if (!notice.isRead) {
                                Text("New", style = PayStripTypography.BodyBold, color = colors.primary)
                            }
                        }
                    }
                }
            }

            TactileButton(
                text = "Mark all as read",
                style = TactileButtonStyle.SECONDARY,
                leadingIcon = Icons.Rounded.DoneAll,
                onClick = { viewModel.markAllNoticesRead() }
            )

            HospitalSceneBanner()
        }
    }

    val sel = selectedNotice
    if (sel != null) {
        ModalBottomSheet(onDismissRequest = { selectedNotice = null }, containerColor = colors.card) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(sel.title, style = PayStripTypography.PageTitle, color = colors.ink, modifier = Modifier.weight(1f))
                    HospitalTag(sel.priority.displayName, if (sel.priority == NoticePriority.URGENT) TagTone.BLOCKED else TagTone.PENDING)
                }
                Text(sel.subtitle, style = PayStripTypography.Body, color = colors.ink)
                if (!sel.acknowledged) {
                    TactileButton("Confirm I read this", leadingIcon = Icons.Rounded.Check, onClick = {
                        viewModel.acknowledgeNotice(sel.id) { res ->
                            selectedNotice = null
                            banner = when (res) {
                                is ActionResult.Success -> res.message to TagTone.READY
                                is ActionResult.Failure -> res.message to TagTone.BLOCKED
                            }
                        }
                    })
                }
                if (canOpenTarget(sel.targetRoute)) {
                    TactileButton("Open related screen", style = TactileButtonStyle.SECONDARY, onClick = {
                        val target = sel.targetRoute
                        selectedNotice = null
                        onNavigateTarget(target)
                    })
                }
                TactileButton("Close", style = TactileButtonStyle.SECONDARY, onClick = { selectedNotice = null })
                Spacer(Modifier.height(8.dp))
            }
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
    val statesCatalog = remember {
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
    var selectedItem by remember { mutableStateOf<Triple<String, String, String>?>(null) }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = stringResource(R.string.errors_and_states),
                unreadNoticeCount = snapshot.notices.count { !it.isRead },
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
                    title = "Simulate offline mode",
                    subtitle = "Test queued local drafts and online-only approvals",
                    checked = snapshot.preferences.offlineModeSimulated,
                    onCheckedChange = { viewModel.toggleOfflineMode(it) }
                )
            }

            Text(
                text = "Each message says what happened and what to do next.",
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
                Text("Next: ${selectedItem!!.third}.", style = PayStripTypography.BodyBold, color = colors.primary)
                TactileButton("Close", style = TactileButtonStyle.PRIMARY, onClick = { selectedItem = null })
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}
