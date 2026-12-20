package com.hospitalpayroll.paystrip.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.hospitalpayroll.paystrip.BuildConfig
import com.hospitalpayroll.paystrip.R
import com.hospitalpayroll.paystrip.data.importexport.ExportCenterEngine
import com.hospitalpayroll.paystrip.data.importexport.ExportColumnPreset
import com.hospitalpayroll.paystrip.data.repository.ActionResult
import com.hospitalpayroll.paystrip.data.repository.PayrollAppSnapshot
import com.hospitalpayroll.paystrip.domain.model.*
import com.hospitalpayroll.paystrip.domain.money.MoneyFormatter
import com.hospitalpayroll.paystrip.domain.policy.RolePermissionPolicy
import com.hospitalpayroll.paystrip.ui.MainViewModel
import com.hospitalpayroll.paystrip.ui.components.*
import com.hospitalpayroll.paystrip.ui.theme.LocalPayStripColors
import com.hospitalpayroll.paystrip.ui.theme.PayStripTypography
import com.hospitalpayroll.paystrip.ui.theme.appStr
import com.hospitalpayroll.paystrip.ui.theme.locDigits
import java.io.File
import java.time.LocalDate

/**
 * Phase 2 Screen: Departments, Designations & Employment Categories Setup
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DepartmentsScreen(
    snapshot: PayrollAppSnapshot,
    viewModel: MainViewModel,
    showBack: Boolean = true,
    onBack: () -> Unit = {},
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = LocalPayStripColors.current
    var tabIdx by remember { mutableIntStateOf(0) } // 0 Depts, 1 Designations, 2 Categories
    var banner by remember { mutableStateOf<Pair<String, TagTone>?>(null) }

    var showDeptSheet by remember { mutableStateOf(false) }
    var editingDept by remember { mutableStateOf<DepartmentMaster?>(null) }
    var deptCode by remember { mutableStateOf("") }
    var deptName by remember { mutableStateOf("") }
    var deptDesc by remember { mutableStateOf("") }
    var deptDefaultBasic by remember { mutableStateOf("") }
    var deptDefaultAllowances by remember { mutableStateOf("") }
    var deptActive by remember { mutableStateOf(true) }

    var showDeptCatSheet by remember { mutableStateOf(false) }
    var dcDeptCode by remember { mutableStateOf("") }
    var dcCatName by remember { mutableStateOf("") }
    var dcBasic by remember { mutableStateOf("") }
    var dcAllow by remember { mutableStateOf("") }
    var selectedMatrixDeptIdx by remember { mutableIntStateOf(0) }

    var showDesigSheet by remember { mutableStateOf(false) }
    var editingDesig by remember { mutableStateOf<DesignationMaster?>(null) }
    var desigName by remember { mutableStateOf("") }
    var desigDeptIdx by remember { mutableIntStateOf(0) }
    var desigActive by remember { mutableStateOf(true) }

    var showCatSheet by remember { mutableStateOf(false) }
    var editingCat by remember { mutableStateOf<CategoryMaster?>(null) }
    var catName by remember { mutableStateOf("") }
    var catDefaultBasic by remember { mutableStateOf("") }
    var catDefaultAllowances by remember { mutableStateOf("") }
    var catActive by remember { mutableStateOf(true) }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = appStr(R.string.departments_setup),
                unreadNoticeCount = snapshot.noticesForCurrentUser().count { !it.isRead },
                showBack = showBack,
                onBack = onBack,
                onNoticesClick = onOpenNotices,
                onSettingsClick = onOpenSettings
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    banner = null
                    when (tabIdx) {
                        0 -> {
                            editingDept = null; deptCode = ""; deptName = ""; deptDesc = ""; deptDefaultBasic = "28000"; deptDefaultAllowances = "8000"; deptActive = true
                            showDeptSheet = true
                        }
                        1 -> {
                            editingDesig = null; desigName = ""; desigDeptIdx = 0; desigActive = true
                            showDesigSheet = true
                        }
                        else -> {
                            editingCat = null; catName = ""; catDefaultBasic = "24000"; catDefaultAllowances = "6000"; catActive = true
                            showCatSheet = true
                        }
                    }
                },
                containerColor = colors.primary,
                contentColor = colors.onPrimary,
                icon = { Icon(Icons.Rounded.Add, null) },
                text = { Text(when (tabIdx) { 0 -> "Add dept"; 1 -> "Add designation"; else -> "Add category" }) }
            )
        }
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(modifier = Modifier.demoTarget("demo_dept_setup")) {
                    FilterTabRow(listOf(appStr(R.string.departments), appStr(R.string.designations), appStr(R.string.categories)), tabIdx) { tabIdx = it }
                }

                when (tabIdx) {
                    0 -> {
                        Text("Department codes stay permanent once created. Tap any department to edit name or base salary.", style = PayStripTypography.Caption, color = colors.muted)
                        SectionBox {
                            snapshot.departments.forEachIndexed { idx, dept ->
                                if (idx > 0) HorizontalDivider(color = colors.line)
                                val staffCount = snapshot.employees.count {
                                    !it.isArchived && (it.departmentCode.equals(dept.code, true) || it.displayDepartmentName.equals(dept.name, true))
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            editingDept = dept
                                            deptCode = dept.code
                                            deptName = dept.name
                                            deptDesc = dept.description
                                            deptDefaultBasic = dept.defaultBasicSalary.stripTrailingZeros().toPlainString()
                                            deptDefaultAllowances = dept.defaultAllowances.stripTrailingZeros().toPlainString()
                                            deptActive = dept.active
                                            showDeptSheet = true
                                        }
                                        .padding(vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        color = Color(dept.bgHex),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            dept.code,
                                            style = PayStripTypography.Code,
                                            color = Color(dept.accentHex),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(dept.name, style = PayStripTypography.BodyBold, color = colors.ink)
                                        Text(
                                            "Base: ${com.hospitalpayroll.paystrip.domain.money.MoneyFormatter.formatInr(dept.defaultBasicSalary)} + ${com.hospitalpayroll.paystrip.domain.money.MoneyFormatter.formatInr(dept.defaultAllowances)} • $staffCount active staff".locDigits(),
                                            style = PayStripTypography.Caption,
                                            color = colors.muted
                                        )
                                    }
                                    HospitalTag(if (dept.active) "Active" else "Inactive", if (dept.active) TagTone.READY else TagTone.PENDING)
                                }
                            }
                        }
                    }

                1 -> {
                    SectionBox {
                        snapshot.designations.forEachIndexed { idx, des ->
                            if (idx > 0) HorizontalDivider(color = colors.line)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        editingDesig = des
                                        desigName = des.name
                                        desigDeptIdx = snapshot.departments.indexOfFirst { it.code == des.departmentCode }.coerceAtLeast(0)
                                        desigActive = des.active
                                        showDesigSheet = true
                                    }
                                    .padding(vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(des.name, style = PayStripTypography.BodyBold, color = colors.ink)
                                    Text("Department code: ${des.departmentCode}", style = PayStripTypography.Caption, color = colors.muted)
                                }
                                HospitalTag(if (des.active) "Active" else "Inactive", if (des.active) TagTone.READY else TagTone.PENDING)
                            }
                        }
                    }
                }

                2 -> {
                    SectionBox {
                        snapshot.categories.forEachIndexed { idx, cat ->
                            if (idx > 0) HorizontalDivider(color = colors.line)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        editingCat = cat
                                        catName = cat.name
                                        catDefaultBasic = cat.defaultBasicSalary.stripTrailingZeros().toPlainString()
                                        catDefaultAllowances = cat.defaultAllowances.stripTrailingZeros().toPlainString()
                                        catActive = cat.active
                                        showCatSheet = true
                                    }
                                    .padding(vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(cat.name, style = PayStripTypography.BodyBold, color = colors.ink)
                                    Text(
                                        "Global default: ${com.hospitalpayroll.paystrip.domain.money.MoneyFormatter.formatInr(cat.defaultBasicSalary)} + ${com.hospitalpayroll.paystrip.domain.money.MoneyFormatter.formatInr(cat.defaultAllowances)}".locDigits(),
                                        style = PayStripTypography.Caption,
                                        color = colors.muted
                                    )
                                }
                                HospitalTag(if (cat.active) "Active" else "Inactive", if (cat.active) TagTone.READY else TagTone.PENDING)
                            }
                        }
                    }

                    if (snapshot.departments.isNotEmpty() && snapshot.categories.isNotEmpty()) {
                        CrossSectionHeader(localizedText("Department × Category Salary Rules", "વિભાગ × શ્રેણી પગાર નિયમો"))
                        val safeDeptIdx = selectedMatrixDeptIdx.coerceIn(0, snapshot.departments.lastIndex)
                        val activeDept = snapshot.departments[safeDeptIdx]
                        PayStripDropdownField(
                            label = localizedText("Select department", "વિભાગ પસંદ કરો"),
                            selectedText = "${activeDept.name} (${activeDept.code})",
                            options = snapshot.departments.map { "${it.name} (${it.code})" }
                        ) { selectedMatrixDeptIdx = it }

                        SectionBox {
                            snapshot.categories.forEachIndexed { idx, cat ->
                                if (idx > 0) HorizontalDivider(color = colors.line)
                                val existingRule = snapshot.deptCategorySalaries.firstOrNull {
                                    it.departmentCode.equals(activeDept.code, ignoreCase = true) &&
                                        it.categoryName.equals(cat.name, ignoreCase = true)
                                }
                                val fallbackPair = com.hospitalpayroll.paystrip.domain.seed.CityCareSeedData.defaultDeptCategorySalary(activeDept.code, cat.name)
                                val b = existingRule?.defaultBasicSalary ?: fallbackPair.first
                                val a = existingRule?.defaultAllowances ?: fallbackPair.second
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            dcDeptCode = activeDept.code
                                            dcCatName = cat.name
                                            dcBasic = b.stripTrailingZeros().toPlainString()
                                            dcAllow = a.stripTrailingZeros().toPlainString()
                                            showDeptCatSheet = true
                                        }
                                        .padding(vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${activeDept.name} • ${cat.name}", style = PayStripTypography.BodyBold, color = colors.ink)
                                        Text(
                                            "Basic ${com.hospitalpayroll.paystrip.domain.money.MoneyFormatter.formatInr(b)} + Allow ${com.hospitalpayroll.paystrip.domain.money.MoneyFormatter.formatInr(a)}".locDigits(),
                                            style = PayStripTypography.Caption,
                                            color = colors.primary
                                        )
                                    }
                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit rule", tint = colors.muted, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(64.dp))
            }
            FloatingFeedbackBanner(
                banner = banner,
                onDismiss = { banner = null },
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
    }

    if (showDeptSheet) {
        var err by remember { mutableStateOf<String?>(null) }
        val isEdit = editingDept != null
        ModalBottomSheet(onDismissRequest = { showDeptSheet = false }, containerColor = colors.card) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(if (isEdit) "Edit department" else "Create department", style = PayStripTypography.PageTitle, color = colors.ink)
                if (isEdit) {
                    KeyValueRow("Permanent code", deptCode, showTopDivider = false, useMonospaceValue = true)
                } else {
                    PayStripTextField("Code (2–6 uppercase letters) *", deptCode, { deptCode = it.uppercase().take(6); err = null }, placeholder = "RAD")
                }
                PayStripTextField("Department name *", deptName, { deptName = it; err = null }, placeholder = "Radiology")
                PayStripTextField("Description", deptDesc, { deptDesc = it }, placeholder = "Diagnostic imaging & CT")
                PayStripTextField("Default basic salary (₹)", deptDefaultBasic, { deptDefaultBasic = it.filter { ch -> ch.isDigit() }; err = null }, placeholder = "28000", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                PayStripTextField("Default allowances (₹)", deptDefaultAllowances, { deptDefaultAllowances = it.filter { ch -> ch.isDigit() }; err = null }, placeholder = "8000", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Department active", style = PayStripTypography.BodyBold, color = colors.ink)
                    Switch(checked = deptActive, onCheckedChange = { deptActive = it })
                }
                if (err != null) StatusNoteBanner(err!!, TagTone.BLOCKED)
                TactileButton("Save department", onClick = {
                    viewModel.saveDepartment(editingDept?.id, deptCode, deptName, deptDesc, deptActive, deptDefaultBasic, deptDefaultAllowances) { res ->
                        when (res) {
                            is ActionResult.Success -> { showDeptSheet = false; banner = res.message to TagTone.READY }
                            is ActionResult.Failure -> err = res.message
                        }
                    }
                })
                TactileButton("Cancel", style = TactileButtonStyle.SECONDARY, onClick = { showDeptSheet = false })
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    if (showDesigSheet && snapshot.departments.isNotEmpty()) {
        var err by remember { mutableStateOf<String?>(null) }
        ModalBottomSheet(onDismissRequest = { showDesigSheet = false }, containerColor = colors.card) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(if (editingDesig != null) "Edit designation" else "Add designation", style = PayStripTypography.PageTitle, color = colors.ink)
                PayStripTextField("Designation title *", desigName, { desigName = it; err = null }, placeholder = "Junior Technician")
                PayStripDropdownField("Department", snapshot.departments[desigDeptIdx].name, snapshot.departments.map { "${it.name} (${it.code})" }) { desigDeptIdx = it }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Active", style = PayStripTypography.BodyBold, color = colors.ink)
                    Switch(checked = desigActive, onCheckedChange = { desigActive = it })
                }
                if (err != null) StatusNoteBanner(err!!, TagTone.BLOCKED)
                TactileButton("Save designation", onClick = {
                    viewModel.saveDesignation(editingDesig?.id, desigName, snapshot.departments[desigDeptIdx].code, desigActive) { res ->
                        when (res) {
                            is ActionResult.Success -> { showDesigSheet = false; banner = res.message to TagTone.READY }
                            is ActionResult.Failure -> err = res.message
                        }
                    }
                })
                TactileButton("Cancel", style = TactileButtonStyle.SECONDARY, onClick = { showDesigSheet = false })
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    if (showCatSheet) {
        var err by remember { mutableStateOf<String?>(null) }
        ModalBottomSheet(onDismissRequest = { showCatSheet = false }, containerColor = colors.card) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(if (editingCat != null) "Edit category" else "Add employment category", style = PayStripTypography.PageTitle, color = colors.ink)
                PayStripTextField("Category name *", catName, { catName = it; err = null }, placeholder = "Visiting Consultant")
                PayStripTextField("Default basic salary (₹)", catDefaultBasic, { catDefaultBasic = it.filter { ch -> ch.isDigit() }; err = null }, placeholder = "32000", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                PayStripTextField("Default allowances (₹)", catDefaultAllowances, { catDefaultAllowances = it.filter { ch -> ch.isDigit() }; err = null }, placeholder = "10000", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Active", style = PayStripTypography.BodyBold, color = colors.ink)
                    Switch(checked = catActive, onCheckedChange = { catActive = it })
                }
                if (err != null) StatusNoteBanner(err!!, TagTone.BLOCKED)
                TactileButton("Save category", onClick = {
                    viewModel.saveCategory(editingCat?.id, catName, catActive, catDefaultBasic, catDefaultAllowances) { res ->
                        when (res) {
                            is ActionResult.Success -> { showCatSheet = false; banner = res.message to TagTone.READY }
                            is ActionResult.Failure -> err = res.message
                        }
                    }
                })
                TactileButton("Cancel", style = TactileButtonStyle.SECONDARY, onClick = { showCatSheet = false })
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    if (showDeptCatSheet) {
        var err by remember { mutableStateOf<String?>(null) }
        ModalBottomSheet(onDismissRequest = { showDeptCatSheet = false }, containerColor = colors.card) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Edit $dcDeptCode × $dcCatName", style = PayStripTypography.PageTitle, color = colors.ink)
                PayStripTextField("Default basic salary (₹) *", dcBasic, { dcBasic = it.filter { ch -> ch.isDigit() }; err = null }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                PayStripTextField("Default allowances (₹) *", dcAllow, { dcAllow = it.filter { ch -> ch.isDigit() }; err = null }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                if (err != null) StatusNoteBanner(err!!, TagTone.BLOCKED)
                TactileButton("Save salary rule", onClick = {
                    viewModel.saveDepartmentCategorySalary(dcDeptCode, dcCatName, dcBasic, dcAllow) { res ->
                        when (res) {
                            is ActionResult.Success -> { showDeptCatSheet = false; banner = res.message to TagTone.READY }
                            is ActionResult.Failure -> err = res.message
                        }
                    }
                })
                TactileButton("Cancel", style = TactileButtonStyle.SECONDARY, onClick = { showDeptCatSheet = false })
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

/**
 * Phase 2 Screen: Admin Notice Composer with Audience, Priority, Expiry, Acknowledgement & Preview
 */
@Composable
fun NoticeComposerScreen(
    snapshot: PayrollAppSnapshot,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = LocalPayStripColors.current
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    val audiences = remember(snapshot.departments) {
        listOf("All employees", "Operators") + snapshot.departments.map { it.name }
    }
    var audIdx by remember { mutableIntStateOf(0) }
    var priorityIdx by remember { mutableIntStateOf(1) }
    var expiryDaysIdx by remember { mutableIntStateOf(1) } // 0=None, 1=7d, 2=14d, 3=30d
    var requiresAck by remember { mutableStateOf(true) }
    var banner by remember { mutableStateOf<Pair<String, TagTone>?>(null) }

    val priorities = listOf(NoticePriority.NORMAL, NoticePriority.IMPORTANT, NoticePriority.URGENT)
    val expiryChoices = listOf("No expiry" to null, "7 days" to 7L, "14 days" to 14L, "30 days" to 30L)
    val expiresDate = expiryChoices[expiryDaysIdx].second?.let { LocalDate.now().plusDays(it) }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = appStr(R.string.new_notice),
                unreadNoticeCount = snapshot.noticesForCurrentUser().count { !it.isRead },
                showBack = true,
                onBack = onBack,
                onNoticesClick = onOpenNotices,
                onSettingsClick = onOpenSettings
            )
        },
        bottomBar = {
            Box(Modifier.padding(horizontal = 16.dp, vertical = 10.dp).navigationBarsPadding()) {
                TactileButton(appStr(R.string.publish_notice), leadingIcon = Icons.Rounded.Campaign, onClick = {
                    viewModel.createNotice(
                        title = title,
                        body = body,
                        audienceTarget = audiences[audIdx],
                        priority = priorities[priorityIdx],
                        expiresDate = expiresDate,
                        requiresAck = requiresAck
                    ) { res ->
                        when (res) {
                            is ActionResult.Success -> {
                                title = ""; body = ""
                                banner = res.message to TagTone.READY
                            }
                            is ActionResult.Failure -> banner = res.message to TagTone.BLOCKED
                        }
                    }
                })
            }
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
            PayStripTextField("Title *", title, { title = it; banner = null }, placeholder = "e.g. December attendance cutoff tomorrow 5 PM")
            PayStripTextField("Notice details *", body, { body = it; banner = null }, singleLine = false, placeholder = "Explain what staff need to check or submit...")
            PayStripDropdownField("Target audience", audiences[audIdx], audiences) { audIdx = it }

            CrossSectionHeader("Priority & acknowledgement")
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                priorities.forEachIndexed { idx, p ->
                    FilterChip(
                        selected = priorityIdx == idx,
                        onClick = { priorityIdx = idx },
                        label = { Text(p.displayName) }
                    )
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                expiryChoices.forEachIndexed { idx, (label, _) ->
                    FilterChip(
                        selected = expiryDaysIdx == idx,
                        onClick = { expiryDaysIdx = idx },
                        label = { Text(label) }
                    )
                }
            }
            SectionBox {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Require staff acknowledgement", style = PayStripTypography.BodyBold, color = colors.ink)
                        Text("Show an 'Acknowledge' button in recipient inbox", style = PayStripTypography.Caption, color = colors.muted)
                    }
                    Switch(checked = requiresAck, onCheckedChange = { requiresAck = it })
                }
            }

            CrossSectionHeader("Preview")
            SectionBox {
                Column(modifier = Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(title.ifBlank { "Notice headline preview" }, style = PayStripTypography.BodyBold, color = colors.ink, modifier = Modifier.weight(1f))
                        HospitalTag(
                            priorities[priorityIdx].displayName,
                            when (priorities[priorityIdx]) {
                                NoticePriority.URGENT -> TagTone.BLOCKED
                                NoticePriority.IMPORTANT -> TagTone.PENDING
                                NoticePriority.NORMAL -> TagTone.READY
                            }
                        )
                    }
                    Text(body.ifBlank { "Body copy will appear here for ${audiences[audIdx]}." }, style = PayStripTypography.Body, color = colors.muted)
                    Text("Audience: ${audiences[audIdx]} • Expires: ${expiresDate?.toString() ?: "None"}", style = PayStripTypography.Caption, color = colors.muted)
                }
            }

            if (banner != null) StatusNoteBanner(banner!!.first, banner!!.second)
        }
    }
}

/**
 * Phase 2 Screen: Export Center (11 datasets, filters, format, column presets, preview CTA)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExportCenterScreen(
    snapshot: PayrollAppSnapshot,
    viewModel: MainViewModel,
    showBack: Boolean = false,
    onBack: () -> Unit = {},
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPreview: () -> Unit,
    onOpenHistory: () -> Unit
) {
    val colors = LocalPayStripColors.current
    val spec by viewModel.exportSpec.collectAsState()
    val user = snapshot.currentUser
    val canViewAudit = user != null && RolePermissionPolicy.hasPermission(user, Permission.VIEW_AUDIT_LOG)

    val allowedDatasets = remember(canViewAudit) {
        ExportDatasetType.entries.filter { !it.requiresAdminOrAudit || canViewAudit }
    }
    val selectedDatasetIdx = allowedDatasets.indexOf(spec.dataset).coerceAtLeast(0)
    val periodIdx = snapshot.periods.indexOfFirst { it.periodId == spec.periodId }.coerceAtLeast(0)
    val availableCols = remember(spec.dataset) { ExportCenterEngine.availableFieldsForDataset(spec.dataset) }

    Column(modifier = Modifier.fillMaxSize()) {
        HospitalTopBar(
            title = appStr(R.string.export_center),
            unreadNoticeCount = snapshot.noticesForCurrentUser().count { !it.isRead },
            showBack = showBack,
            onBack = onBack,
            onNoticesClick = onOpenNotices,
            onSettingsClick = onOpenSettings,
            trailingAction = {
                IconButton(onClick = onOpenHistory, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.History, contentDescription = "Export history", tint = Color.White)
                }
            }
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            PayStripDropdownField(
                label = "1. Choose dataset (${allowedDatasets.size} available)",
                selectedText = allowedDatasets[selectedDatasetIdx].displayName,
                options = allowedDatasets.map { it.displayName }
            ) { idx ->
                val ds = allowedDatasets[idx]
                viewModel.updateExportSpec {
                    it.copy(
                        dataset = ds,
                        customFields = ExportCenterEngine.availableFieldsForDataset(ds).take(8)
                    )
                }
            }

            CrossSectionHeader("2. File format")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .demoTarget("demo_export_center"),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ExportFormat.entries.forEach { fmt ->
                    val label = when (fmt) {
                        ExportFormat.CSV -> "CSV"
                        ExportFormat.XLSX -> "Excel (.xlsx)"
                        ExportFormat.PDF -> "PDF report"
                        ExportFormat.PRINT -> "System Print"
                    }
                    FilterChip(
                        selected = spec.format == fmt,
                        onClick = { viewModel.updateExportSpec { it.copy(format = fmt) } },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = colors.primary, selectedLabelColor = colors.onPrimary)
                    )
                }
            }

            PayStripDropdownField(
                label = "3. Pay period",
                selectedText = snapshot.periods[periodIdx].label,
                options = snapshot.periods.map { it.label }
            ) { idx ->
                val p = snapshot.periods[idx]
                viewModel.updateExportSpec { it.copy(periodId = p.periodId, periodLabel = p.label) }
            }

            CrossSectionHeader("4. Filters & sorting")
            val depts = remember(snapshot.departments) { listOf("All departments") + snapshot.departments.map { it.name } }
            val currentDeptIdx = depts.indexOfFirst { it.equals(spec.departmentFilter ?: "All departments", true) }.coerceAtLeast(0)
            PayStripDropdownField("Department", depts[currentDeptIdx], depts) { idx ->
                viewModel.updateExportSpec { it.copy(departmentFilter = if (idx == 0) null else depts[idx]) }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val readChoices = listOf(null to "All status", EmployeeReadiness.READY to "Ready", EmployeeReadiness.PENDING to "Pending", EmployeeReadiness.BLOCKED to "Blocked")
                readChoices.forEach { (r, label) ->
                    FilterChip(
                        selected = spec.readinessFilter == r,
                        onClick = { viewModel.updateExportSpec { it.copy(readinessFilter = r) } },
                        label = { Text(label) }
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ExportSortField.entries.forEach { sf ->
                    FilterChip(
                        selected = spec.sortField == sf,
                        onClick = {
                            viewModel.updateExportSpec {
                                if (it.sortField == sf) it.copy(sortAscending = !it.sortAscending)
                                else it.copy(sortField = sf, sortAscending = true)
                            }
                        },
                        label = { Text("${sf.displayName}${if (spec.sortField == sf) (if (spec.sortAscending) " ↑" else " ↓") else ""}") }
                    )
                }
            }

            SectionBox {
                ExportToggleRow("Include archived employees", "Inactive records stay excluded unless enabled", spec.includeArchived) { v ->
                    viewModel.updateExportSpec { it.copy(includeArchived = v) }
                }
                HorizontalDivider(color = colors.line)
                ExportToggleRow("Join attendance totals by ID", "Summarizes daily marks without duplicating staff rows", spec.includeAttendanceDetails) { v ->
                    viewModel.updateExportSpec { it.copy(includeAttendanceDetails = v) }
                }
                HorizontalDivider(color = colors.line)
                ExportToggleRow("Mask bank, PAN & contact IDs", "Applies •••• masking in spreadsheet and PDF outputs", spec.maskSensitiveFields) { v ->
                    viewModel.updateExportSpec { it.copy(maskSensitiveFields = v) }
                }
            }

            CrossSectionHeader("5. Columns & field preset")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ExportColumnPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = spec.columnPreset == preset,
                        onClick = {
                            viewModel.updateExportSpec {
                                it.copy(
                                    columnPreset = preset,
                                    customFields = if (preset == ExportColumnPreset.CUSTOM) it.customFields else preset.fields.filter { f -> f in availableCols }
                                )
                            }
                        },
                        label = { Text(preset.displayName) }
                    )
                }
            }

            if (spec.columnPreset == ExportColumnPreset.CUSTOM) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    availableCols.forEach { col ->
                        val checked = col in spec.customFields
                        FilterChip(
                            selected = checked,
                            onClick = {
                                viewModel.updateExportSpec { cur ->
                                    val next = if (checked) (cur.customFields - col) else (cur.customFields + col)
                                    cur.copy(customFields = next.ifEmpty { listOf(col) })
                                }
                            },
                            label = { Text(col, fontSize = 12.sp) }
                        )
                    }
                }
            }

            TactileButton(appStr(R.string.view_recent_export_history), style = TactileButtonStyle.SECONDARY, leadingIcon = Icons.Rounded.History, onClick = onOpenHistory)
        }

        Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
            TactileButton(appStr(R.string.preview_check_data), leadingIcon = Icons.Rounded.TableView, onClick = onOpenPreview)
        }
    }
}

@Composable
private fun ExportToggleRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val colors = LocalPayStripColors.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = PayStripTypography.BodyBold, color = colors.ink)
            Text(subtitle, style = PayStripTypography.Caption, color = colors.muted)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/**
 * Phase 2 Screen: Export Data Preview (First 5 rows + totals + unmatched attendance IDs + Export/Print)
 */
@Composable
fun ExportPreviewScreen(
    snapshot: PayrollAppSnapshot,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenHistory: () -> Unit
) {
    val colors = LocalPayStripColors.current
    val spec by viewModel.exportSpec.collectAsState()
    val preview = remember(snapshot, spec) { viewModel.buildExportPreview(spec) } ?: return
    val includePaise = snapshot.rules.roundingMode == RoundingModeSetting.EXACT_PAISE
    var statusBanner by remember { mutableStateOf<Pair<String, TagTone>?>(null) }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = appStr(R.string.fields_data_preview),
                unreadNoticeCount = snapshot.noticesForCurrentUser().count { !it.isRead },
                showBack = true,
                onBack = onBack,
                onNoticesClick = onOpenNotices,
                onSettingsClick = onOpenSettings
            )
        },
        bottomBar = {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TactileButton(appStr(R.string.print_pdf), style = TactileButtonStyle.SECONDARY, leadingIcon = Icons.Rounded.Print, modifier = Modifier.weight(1f), onClick = {
                        viewModel.runExport(spec.copy(format = ExportFormat.PRINT), launchPrint = true) { res ->
                            statusBanner = when (res) {
                                is ActionResult.Success -> res.message to TagTone.READY
                                is ActionResult.Failure -> res.message to TagTone.BLOCKED
                            }
                        }
                    })
                    TactileButton("Export ${spec.format.extension.uppercase()}", leadingIcon = Icons.Rounded.FileDownload, modifier = Modifier.weight(1f), onClick = {
                        viewModel.runExport(spec, launchPrint = spec.format == ExportFormat.PRINT) { res ->
                            statusBanner = when (res) {
                                is ActionResult.Success -> res.message to TagTone.READY
                                is ActionResult.Failure -> res.message to TagTone.BLOCKED
                            }
                        }
                    })
                }
            }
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
            StatusNoteBanner(
                "${preview.totalRecordCount} row(s) • ${preview.headers.size} columns • ${preview.filterSummary}",
                if (preview.totalRecordCount > 0) TagTone.READY else TagTone.PENDING
            )

            if (preview.unmatchedAttendanceIds.isNotEmpty()) {
                StatusNoteBanner(
                    "Unmatched attendance IDs excluded cleanly: ${preview.unmatchedAttendanceIds.joinToString(", ")}",
                    TagTone.PENDING
                )
            }

            if (statusBanner != null) {
                StatusNoteBanner(statusBanner!!.first, statusBanner!!.second)
                if (statusBanner!!.second == TagTone.READY) {
                    TactileButton("Open export history", style = TactileButtonStyle.SECONDARY, onClick = onOpenHistory)
                }
            }

            SectionBox {
                KeyValueRow("Total records", "${preview.totalRecordCount}", showTopDivider = false)
                if (preview.totalNet > java.math.BigDecimal.ZERO || preview.totalGross > java.math.BigDecimal.ZERO) {
                    KeyValueRow("Total gross", MoneyFormatter.formatInr(preview.totalGross, includePaise))
                    KeyValueRow("Total deductions", MoneyFormatter.formatInr(preview.totalDeductions, includePaise))
                    KeyValueRow("Total net payable", MoneyFormatter.formatInr(preview.totalNet, includePaise), valueColor = colors.primary)
                }
            }

            CrossSectionHeader("First ${preview.previewRows.size} rows preview (scroll horizontally)")
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.card,
                border = BorderStroke(1.dp, colors.line)
            ) {
                Column(modifier = Modifier.horizontalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.background(Color(0xFF0B6E69), RoundedCornerShape(6.dp)).padding(vertical = 8.dp, horizontal = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        preview.headers.forEach { h ->
                            Text(
                                text = h,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                maxLines = 1,
                                modifier = Modifier.width(120.dp)
                            )
                        }
                    }
                    if (preview.previewRows.isEmpty()) {
                        Text("No rows match the selected filters.", style = PayStripTypography.Body, color = colors.muted, modifier = Modifier.padding(8.dp))
                    } else {
                        preview.previewRows.forEachIndexed { rIdx, row ->
                            if (rIdx > 0) HorizontalDivider(color = colors.line)
                            Row(modifier = Modifier.padding(vertical = 6.dp, horizontal = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                row.forEach { cell ->
                                    Text(
                                        text = cell,
                                        color = colors.ink,
                                        fontSize = 12.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.width(120.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Phase 2 Screen: Export History (Persistent MongoDB Realm log + reopen/share)
 */
@Composable
fun ExportHistoryScreen(
    snapshot: PayrollAppSnapshot,
    onBack: () -> Unit,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = LocalPayStripColors.current
    val context = LocalContext.current
    var banner by remember { mutableStateOf<Pair<String, TagTone>?>(null) }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = appStr(R.string.export_history),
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StatusNoteBanner("Sensitive payroll files are retained for 7 days in local private cache and logged in the audit trail.", TagTone.PENDING)
            if (banner != null) StatusNoteBanner(banner!!.first, banner!!.second)

            if (snapshot.exportHistory.isEmpty()) {
                StatusNoteBanner("No exports created yet.", TagTone.PENDING)
            } else {
                snapshot.exportHistory.forEach { job ->
                    SectionBox {
                        Column(modifier = Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(job.title, style = PayStripTypography.BodyBold, color = colors.ink, modifier = Modifier.weight(1f))
                                HospitalTag(job.format, TagTone.READY)
                            }
                            Text("${job.recordCount} records • ${job.createdBy} • ${job.timestampLabel}", style = PayStripTypography.Caption, color = colors.muted)
                            Text(job.filterSummary, style = PayStripTypography.Caption, color = colors.muted)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(job.retentionNote, style = PayStripTypography.Caption, color = colors.amber)
                                val file = job.filePath?.let { File(it) }?.takeIf { it.exists() }
                                if (file != null) {
                                    TextButton(onClick = {
                                        runCatching {
                                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                            val mime = when (file.extension.lowercase()) {
                                                "csv" -> "text/csv"
                                                "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                                                else -> "application/pdf"
                                            }
                                            val intent = Intent(Intent.ACTION_SEND).apply {
                                                type = mime
                                                putExtra(Intent.EXTRA_STREAM, uri)
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            context.startActivity(Intent.createChooser(intent, job.title))
                                        }.onFailure {
                                            banner = (it.message ?: "Unable to share file.") to TagTone.BLOCKED
                                        }
                                    }) {
                                        Text("Share", color = colors.primary, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Phase 2 Screen: Payroll Calculation Audit & Verification Inventory
 */
@Composable
fun CalculationAuditScreen(
    snapshot: PayrollAppSnapshot,
    onBack: () -> Unit,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = LocalPayStripColors.current
    val findings = snapshot.calculationAuditFindings
    val verifiedCount = findings.count { it.status == AuditFindingStatus.VERIFIED }
    val fixedCount = findings.count { it.status == AuditFindingStatus.FIXED }

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = appStr(R.string.calculation_audit),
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StatusNoteBanner(
                "Engine audited & verified: $verifiedCount verified rule area(s), $fixedCount edge-case fix(es) applied and covered by automated unit tests.",
                TagTone.READY
            )

            SectionBox {
                KeyValueRow(appStr(R.string.policy_version), snapshot.rules.version, showTopDivider = false)
                KeyValueRow(appStr(R.string.net_pay_rounding), snapshot.rules.roundingMode.localizedLabel())
                KeyValueRow(appStr(R.string.ot_rate_label), MoneyFormatter.formatInr(snapshot.rules.overtimeHourlyRate))
                KeyValueRow(
                    localizedText("Unpaid leave rate", "બિન-ચૂકવેલ રજા દર"),
                    localizedText("(Basic + Allowances) ÷ Days", "(બેઝિક + ભથ્થા) ÷ દિવસો")
                )
                KeyValueRow(localizedText("Negative net floor", "નકારાત્મક પગાર મર્યાદા"), "₹0")
            }

            CrossSectionHeader("Audited rules & test inventory")
            findings.forEach { f ->
                SectionBox {
                    Column(modifier = Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(f.area, style = PayStripTypography.BodyBold, color = colors.ink, modifier = Modifier.weight(1f))
                            HospitalTag(
                                f.status.displayName,
                                when (f.status) {
                                    AuditFindingStatus.VERIFIED, AuditFindingStatus.FIXED -> TagTone.READY
                                    AuditFindingStatus.INCOMPLETE -> TagTone.PENDING
                                    AuditFindingStatus.UNVERIFIED -> TagTone.BLOCKED
                                }
                            )
                        }
                        Text("Code: ${f.codeInspected}", style = PayStripTypography.Code, color = colors.primary)
                        Text("Cases: ${f.testCaseSummary}", style = PayStripTypography.Caption, color = colors.muted)
                        Text("Resolution: ${f.resolution}", style = PayStripTypography.Body, color = colors.ink)
                    }
                }
            }
        }
    }
}

/**
 * Phase 2 Screen: About the Developer (Official Atmiya University Logo + Viraj Garach attribution)
 */
@Composable
fun AboutDeveloperScreen(
    snapshot: PayrollAppSnapshot,
    onBack: () -> Unit,
    onOpenNotices: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = LocalPayStripColors.current

    Scaffold(
        containerColor = colors.background,
        topBar = {
            HospitalTopBar(
                title = appStr(R.string.about_developer),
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
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ClipboardChartCard {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        modifier = Modifier.size(96.dp),
                        shape = CircleShape,
                        color = Color.White,
                        border = BorderStroke(2.dp, colors.primary),
                        shadowElevation = 2.dp
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.atmiya_university_logo),
                            contentDescription = "Atmiya University emblem",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().padding(10.dp)
                        )
                    }
                    Text(
                        text = "The Pay Strip — Hospital Payroll",
                        style = PayStripTypography.PageTitle,
                        color = colors.ink
                    )
                    Text(
                        text = "Version ${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                        style = PayStripTypography.Code,
                        color = colors.primary
                    )
                }
            }

            CrossSectionHeader(localizedText("Developer & Academic Profile", "ડેવલપર અને શૈક્ષણિક પ્રોફાઇલ"))
            SectionBox {
                KeyValueRow(localizedText("Developer", "ડેવલપર"), "Viraj Garach", showTopDivider = false)
                KeyValueRow(localizedText("University", "યુનિવર્સિટી"), "Atmiya University")
                KeyValueRow(localizedText("Programme", "અભ્યાસક્રમ"), "B. Tech IT")
                KeyValueRow(localizedText("Enrollment No.", "એનરોલમેન્ટ નં."), "240004022", useMonospaceValue = true)
            }

            CrossSectionHeader(localizedText("Project Overview", "પ્રોજેક્ટ પરિચય"))
            SectionBox {
                Column(modifier = Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        localizedText(
                            "An offline-first Hospital Employee Payroll Management Android application designed around CityCare General Hospital workflows: staff identity & attendance, exception checks, multi-role separation of duties, approval gating, payslip archival, and multi-format reporting.",
                            "સિટી કેર હોસ્પિટલ માટે ઓફલાઇન-ફર્સ્ટ હોસ્પિટલ કર્મચારી પેરોલ મેનેજમેન્ટ Android એપ્લિકેશન: સ્ટાફ ઓળખ, હાજરી, અપવાદ ચકાસણી, મલ્ટી-રોલ SoD, મંજૂરી અને મલ્ટી-ફોર્મેટ રિપોર્ટિંગ."
                        ),
                        style = PayStripTypography.Body,
                        color = colors.ink
                    )
                }
            }

            CrossSectionHeader(localizedText("Verified Technical Stack", "ટેકનિકલ સ્ટેક"))
            SectionBox {
                KeyValueRow("UI Framework", "Kotlin • Compose M3", showTopDivider = false)
                KeyValueRow(localizedText("Offline Database", "ઓફલાઇન ડેટાબેઝ"), "MongoDB Realm 3.0")
                KeyValueRow(appStr(R.string.section_security), "AES-256 + PBKDF2")
                KeyValueRow(localizedText("Staff IDs", "સ્ટાફ ID"), "ZXing Code-128 & QR")
                HorizontalDivider(color = colors.line)
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(localizedText("Supported Exports & Print", "સપોર્ટેડ એક્સપોર્ટ અને પ્રિન્ટ"), style = PayStripTypography.Body, color = colors.ink)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("CSV", "OpenXML .xlsx", "Multi-Page PDF", "Android Print").forEach { tag ->
                            Surface(
                                color = Color(0xFFEAF5F3),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, colors.line)
                            ) {
                                Text(
                                    text = tag,
                                    style = PayStripTypography.Caption,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.primary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }

            StatusNoteBanner(
                text = "Attribution notice: This university emblem identifies Viraj Garach's B. Tech IT academic project at Atmiya University and does not imply official institutional endorsement or production hospital affiliation.",
                tone = TagTone.PENDING
            )
        }
    }
}
