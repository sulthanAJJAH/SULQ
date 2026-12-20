package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.EipoOrder
import com.example.data.model.EipoTimelineStep
import com.example.data.model.WalletTxType
import com.example.data.util.IdxUtils
import com.example.ui.components.MetricCell
import com.example.ui.theme.AccentAmber
import com.example.ui.theme.AccentAmberSoft
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.BearRed
import com.example.ui.theme.BearRedSoft
import com.example.ui.theme.BgSurface
import com.example.ui.theme.BgVoid
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.BullGreen
import com.example.ui.theme.BullGreenSoft
import com.example.ui.theme.CardElevated
import com.example.ui.theme.CardSurface
import com.example.ui.theme.NumericCaption
import com.example.ui.theme.NumericDisplayLarge
import com.example.ui.theme.NumericTitle
import com.example.ui.theme.TextInverse
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.SulqUiState

private enum class ProfileSubTab(val label: String) {
    OVERVIEW("Profil & Manajemen"),
    EIPO("e-IPO"),
    HISTORY("Riwayat Saldo")
}

@Composable
fun ProfileScreen(
    state: SulqUiState,
    onBack: () -> Unit,
    onDeposit: (Double, String) -> Unit,
    onWithdraw: (Double, String) -> Unit,
    onToggleTempLock: () -> Unit,
    onCompleteEipo: (String) -> Unit,
    onSubmitNewEipo: (String, String, Int, Double) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    var subTab by remember { mutableStateOf(ProfileSubTab.OVERVIEW) }
    var showDepositDialog by remember { mutableStateOf(false) }
    var showWithdrawDialog by remember { mutableStateOf(false) }
    var showNewEipoDialog by remember { mutableStateOf(false) }
    var infoDialogTitle by remember { mutableStateOf<String?>(null) }
    var infoDialogBody by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BgVoid)
            .testTag("profile_screen")
    ) {
        // Top Header with Back
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(BgSurface)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("profile_back_button")) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = TextPrimary
                )
            }
            Text(
                text = "Akun & e-IPO",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary,
                modifier = Modifier.weight(1f)
            )
            if (state.walletState.isTemporarilyLocked) {
                Surface(color = BearRedSoft, shape = RoundedCornerShape(6.dp)) {
                    Text(
                        text = "TERKUNCI",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = BearRed,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
        HorizontalDivider(color = BorderSubtle, thickness = 0.8.dp)

        // Sub-Tab Switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(CardSurface)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ProfileSubTab.entries.forEach { tab ->
                val selected = subTab == tab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) BullGreenSoft else CardSurface)
                        .clickable { subTab = tab }
                        .padding(vertical = 10.dp)
                        .testTag("profile_tab_${tab.name}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (selected) BullGreen else TextSecondary,
                        maxLines = 1
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (subTab) {
                ProfileSubTab.OVERVIEW -> {
                    // SulthanDiviw Identity Header
                    item {
                        Surface(
                            color = CardSurface,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, BorderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.img_profile_avatar),
                                    contentDescription = "SulthanDiviw",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(58.dp)
                                        .clip(CircleShape)
                                        .border(2.dp, BullGreen, CircleShape)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = state.userDisplayName,
                                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = state.userEmail.ifBlank { "Lihat Profil • Investor BEI (Simulasi)" },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = BullGreen
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (state.isCloudSynced) {
                                            Icon(Icons.Default.CloudDone, contentDescription = null, tint = BullGreen, modifier = Modifier.size(13.dp))
                                        }
                                        Text(
                                            text = if (state.isCloudSynced) "Cloud Sync Aktif • Status: ${if (state.walletState.isTemporarilyLocked) "Terkunci" else "Aktif"}"
                                            else "ID: SLQ-009184 • Status: ${if (state.walletState.isTemporarilyLocked) "Blokir Sementara" else "Aktif"}",
                                            style = NumericCaption,
                                            color = TextMuted
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Trading Balance & Equity Card (Default Rp100.000.000)
                    item {
                        Surface(
                            color = CardSurface,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, BorderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Total Trading Balance",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                    Surface(color = CardElevated, shape = RoundedCornerShape(5.dp)) {
                                        Text(
                                            text = "Paper / Simulasi",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = AccentAmber,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = IdxUtils.formatRupiah(state.walletState.tradingBalanceIdr),
                                    style = NumericDisplayLarge,
                                    color = TextPrimary
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Total Equity: ${IdxUtils.formatRupiah(state.walletState.equityValueIdr)}",
                                    style = NumericCaption,
                                    color = BullGreen
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { showDepositDialog = true },
                                        colors = ButtonDefaults.buttonColors(containerColor = BullGreen, contentColor = TextInverse),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f).testTag("deposit_button")
                                    ) {
                                        Icon(Icons.Default.ArrowDownward, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Deposit", fontWeight = FontWeight.Bold)
                                    }
                                    OutlinedButton(
                                        onClick = { showWithdrawDialog = true },
                                        border = BorderStroke(1.dp, BorderSubtle),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.weight(1f).testTag("withdraw_button")
                                    ) {
                                        Icon(Icons.Default.ArrowUpward, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Withdraw", color = TextPrimary)
                                    }
                                    OutlinedButton(
                                        onClick = { subTab = ProfileSubTab.HISTORY },
                                        border = BorderStroke(1.dp, BorderSubtle),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.Default.History, contentDescription = "Riwayat", tint = TextSecondary, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }

                    // Management Menus
                    item {
                        Surface(
                            color = CardSurface,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, BorderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column {
                                ProfileMenuItem(
                                    icon = Icons.Default.Person,
                                    title = "Akun",
                                    subtitle = "SulthanDiviw • Profil Trader BEI",
                                    onClick = {
                                        infoDialogTitle = "Informasi Akun"
                                        infoDialogBody = "Nama: SulthanDiviw\nID Akun: SLQ-009184\nZona Waktu: Asia/Jakarta (WIB)\nMode Data: Yahoo Finance Live + RSS Asli + Firebase AI Logic."
                                    }
                                )
                                HorizontalDivider(color = BorderSubtle, thickness = 0.6.dp)
                                ProfileMenuItem(
                                    icon = Icons.Default.AdminPanelSettings,
                                    title = "Manajemen & Pengelola Website",
                                    subtitle = "Status engine sync, cache, & jadwal WIB",
                                    onClick = {
                                        infoDialogTitle = "Manajemen & Pengelola SULQ"
                                        infoDialogBody = "• Polling Market Open: 12 detik (Yahoo Finance v8)\n• Refresh Berita RSS: 60 detik (CNBC, Antara, Kontan)\n• Cache Lokal: Aktif (DataStore Preferences)\n• Emiten Terpasang: ${state.universe.size} saham BEI\n• Status Sinkron: ${state.lastSyncTimeWib}"
                                    }
                                )
                                HorizontalDivider(color = BorderSubtle, thickness = 0.6.dp)
                                ProfileMenuItem(
                                    icon = Icons.Default.Security,
                                    title = "Keamanan",
                                    subtitle = "App Check attestation & perlindungan HTTPS",
                                    onClick = {
                                        infoDialogTitle = "Keamanan Aplikasi"
                                        infoDialogBody = "Seluruh koneksi data menggunakan HTTPS terenkripsi (usesCleartextTraffic=false). Fitur AI Analyst dilindungi oleh Firebase App Check."
                                    }
                                )
                                HorizontalDivider(color = BorderSubtle, thickness = 0.6.dp)
                                ProfileMenuItem(
                                    icon = Icons.Default.Devices,
                                    title = "Perangkat Terhubung",
                                    subtitle = "Perangkat Android ini (Aktif sekarang)",
                                    onClick = {
                                        infoDialogTitle = "Perangkat Terhubung"
                                        infoDialogBody = "1. Android SULQ Terminal — Sesi Lokal Aktif (${IdxUtils.nowWibTimeShort()})."
                                    }
                                )
                                HorizontalDivider(color = BorderSubtle, thickness = 0.6.dp)
                                ProfileMenuItem(
                                    icon = Icons.Default.Link,
                                    title = "Akun Terhubung",
                                    subtitle = "Yahoo Finance, RSS BEI, TradingView, Gemini AI",
                                    onClick = {
                                        infoDialogTitle = "Integrasi Terhubung"
                                        infoDialogBody = "• Yahoo Finance Chart API (Live .JK / ^JKSE)\n• TradingView Widget (IDX:{KODE})\n• RSS Feed (CNBC, Antara, Kontan)\n• Firebase AI Logic (Gemini Analyst)"
                                    }
                                )
                                HorizontalDivider(color = BorderSubtle, thickness = 0.6.dp)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(BearRedSoft),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.Lock, contentDescription = null, tint = BearRed, modifier = Modifier.size(18.dp))
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Blokir Akun Sementara",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = TextPrimary
                                        )
                                        Text(
                                            text = "Kunci Deposit, Withdraw, & order e-IPO",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextMuted
                                        )
                                    }
                                    Switch(
                                        checked = state.walletState.isTemporarilyLocked,
                                        onCheckedChange = { onToggleTempLock() },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = TextPrimary,
                                            checkedTrackColor = BearRed
                                        ),
                                        modifier = Modifier.testTag("temp_lock_switch")
                                    )
                                }
                            }
                        }
                    }

                    // Shortcut card to e-IPO
                    item {
                        Surface(
                            color = BullGreenSoft,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, BullGreen.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { subTab = ProfileSubTab.EIPO }
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = "Kelola Pesanan e-IPO",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = BullGreen
                                    )
                                    Text(
                                        text = "${state.eipoOrders.size} pesanan terdaftar • Cek timeline & alokasi",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextPrimary
                                    )
                                }
                                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = BullGreen)
                            }
                        }
                    }

                    // Sign Out button
                    item {
                        OutlinedButton(
                            onClick = onSignOut,
                            border = BorderStroke(1.dp, BearRed.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("sign_out_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = BearRed, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Keluar dari Akun Google",
                                color = BearRed,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                ProfileSubTab.EIPO -> {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = "Pesanan e-IPO",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Simulasi pemesanan & pelacakan penjatahan Pool",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            Button(
                                onClick = { showNewEipoDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = BullGreen, contentColor = TextInverse),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Pesan", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    items(state.eipoOrders, key = { it.orderId }) { order ->
                        EipoOrderCard(
                            order = order,
                            onMarkCompleted = { onCompleteEipo(order.orderId) }
                        )
                    }
                }

                ProfileSubTab.HISTORY -> {
                    if (state.walletState.transactions.isEmpty()) {
                        item {
                            Surface(
                                color = CardSurface,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Belum ada riwayat transaksi saldo.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                    modifier = Modifier.padding(20.dp)
                                )
                            }
                        }
                    } else {
                        items(state.walletState.transactions, key = { it.id }) { tx ->
                            val isCredit = tx.type == WalletTxType.DEPOSIT || tx.type == WalletTxType.EIPO_REFUND
                            Surface(
                                color = CardSurface,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, BorderSubtle),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(if (isCredit) BullGreenSoft else BearRedSoft),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (isCredit) Icons.Default.ArrowDownward else Icons.Default.ArrowUpward,
                                            contentDescription = null,
                                            tint = if (isCredit) BullGreen else BearRed,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = tx.type.label,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = TextPrimary
                                        )
                                        Text(
                                            text = tx.note,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary
                                        )
                                        Text(
                                            text = tx.timestampWib,
                                            style = NumericCaption,
                                            color = TextMuted
                                        )
                                    }
                                    Text(
                                        text = "${if (isCredit) "+" else "-"}${IdxUtils.formatRupiah(tx.amountIdr)}",
                                        style = NumericTitle,
                                        color = if (isCredit) BullGreen else BearRed
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    // Deposit / Withdraw Dialogs
    if (showDepositDialog) {
        AmountActionDialog(
            title = "Deposit Saldo Trading",
            confirmLabel = "Deposit",
            onDismiss = { showDepositDialog = false },
            onConfirm = { amount, note ->
                onDeposit(amount, note)
                showDepositDialog = false
            }
        )
    }

    if (showWithdrawDialog) {
        AmountActionDialog(
            title = "Withdraw Saldo Trading",
            confirmLabel = "Withdraw",
            onDismiss = { showWithdrawDialog = false },
            onConfirm = { amount, note ->
                onWithdraw(amount, note)
                showWithdrawDialog = false
            }
        )
    }

    if (showNewEipoDialog) {
        NewEipoDialog(
            onDismiss = { showNewEipoDialog = false },
            onSubmit = { ticker, name, lots, price ->
                onSubmitNewEipo(ticker, name, lots, price)
                showNewEipoDialog = false
            }
        )
    }

    if (infoDialogTitle != null) {
        AlertDialog(
            onDismissRequest = { infoDialogTitle = null },
            containerColor = CardElevated,
            title = { Text(infoDialogTitle!!, color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = { Text(infoDialogBody, color = TextSecondary, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(onClick = { infoDialogTitle = null }) {
                    Text("Tutup", color = BullGreen)
                }
            }
        )
    }
}

@Composable
private fun ProfileMenuItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(CardElevated),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(18.dp))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = TextPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
        }
        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = TextMuted)
    }
}

@Composable
private fun EipoOrderCard(
    order: EipoOrder,
    onMarkCompleted: () -> Unit
) {
    val badgeColor = if (order.isCompleted) BullGreen else AccentAmber
    val badgeBg = if (order.isCompleted) BullGreenSoft else AccentAmberSoft

    Surface(
        color = CardSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("eipo_order_card_${order.orderId}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Order ID + Status Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Your Order ID", style = MaterialTheme.typography.labelSmall, color = TextMuted)
                    Text(
                        text = order.orderId,
                        style = NumericTitle.copy(fontWeight = FontWeight.Bold),
                        color = TextPrimary
                    )
                }
                Surface(color = badgeBg, shape = RoundedCornerShape(6.dp)) {
                    Text(
                        text = order.statusBadge,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "${order.ticker} — ${order.companyName}",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = BullGreen
            )

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = BorderSubtle, thickness = 0.6.dp)
            Spacer(modifier = Modifier.height(10.dp))

            // Order Details Grid
            Row(modifier = Modifier.fillMaxWidth()) {
                MetricCell("Allocation Type", order.allocationType, modifier = Modifier.weight(1f))
                MetricCell("Jumlah Lot", "${order.lotOrdered} Lot", modifier = Modifier.weight(1f))
                MetricCell("Bonus Waran", "${order.warrantBonusLots} Lot", valueColor = BullGreen, modifier = Modifier.weight(1f))
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                MetricCell("Harga Pesanan", "Rp${IdxUtils.formatStockPrice(order.pricePerShare)}", modifier = Modifier.weight(1f))
                MetricCell("Nilai Pemesanan", IdxUtils.formatRupiah(order.orderValueIdr), valueColor = TextPrimary, modifier = Modifier.weight(2f))
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Timeline Pemesanan",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary
            )
            Spacer(modifier = Modifier.height(8.dp))

            order.timeline.forEachIndexed { idx, step ->
                TimelineRow(step = step, isLast = idx == order.timeline.lastIndex)
            }

            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = onMarkCompleted,
                enabled = !order.isCompleted,
                colors = ButtonDefaults.buttonColors(
                    containerColor = BullGreen,
                    contentColor = TextInverse,
                    disabledContainerColor = CardElevated,
                    disabledContentColor = TextMuted
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("eipo_done_button_${order.orderId}")
            ) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (order.isCompleted) "Pesanan Selesai" else "Selesai",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun TimelineRow(step: EipoTimelineStep, isLast: Boolean) {
    val dotColor = when {
        step.isDone -> BullGreen
        step.isCurrent -> AccentAmber
        else -> BorderSubtle
    }
    Row(modifier = Modifier.fillMaxWidth()) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            if (!isLast) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(34.dp)
                        .background(if (step.isDone) BullGreen.copy(alpha = 0.55f) else BorderSubtle)
                )
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.padding(bottom = if (isLast) 0.dp else 10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = step.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (step.isDone || step.isCurrent) TextPrimary else TextMuted
                )
                Text(
                    text = step.dateLabel,
                    style = NumericCaption,
                    color = if (step.isDone) BullGreen else if (step.isCurrent) AccentAmber else TextMuted
                )
            }
            Text(
                text = step.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
    }
}

@Composable
private fun AmountActionDialog(
    title: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (Double, String) -> Unit
) {
    var amountText by remember { mutableStateOf("5000000") }
    var noteText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardElevated,
        title = { Text(title, color = TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter(Char::isDigit) },
                    label = { Text("Nominal (Rp)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Catatan (opsional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountText.toDoubleOrNull() ?: 0.0
                    if (amt > 0.0) onConfirm(amt, noteText)
                },
                colors = ButtonDefaults.buttonColors(containerColor = BullGreen, contentColor = TextInverse)
            ) {
                Text(confirmLabel, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal", color = TextSecondary)
            }
        }
    )
}

@Composable
private fun NewEipoDialog(
    onDismiss: () -> Unit,
    onSubmit: (String, String, Int, Double) -> Unit
) {
    var ticker by remember { mutableStateOf("IDXN") }
    var company by remember { mutableStateOf("PT Nusantara Digital Tbk") }
    var lots by remember { mutableStateOf("50") }
    var price by remember { mutableStateOf("200") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardElevated,
        title = { Text("Pesan e-IPO Baru (Simulasi)", color = TextPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = ticker, onValueChange = { ticker = it.uppercase().take(4) }, label = { Text("Kode Emiten") }, singleLine = true)
                OutlinedTextField(value = company, onValueChange = { company = it }, label = { Text("Nama Perusahaan") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = lots, onValueChange = { lots = it.filter(Char::isDigit) }, label = { Text("Lot") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = price, onValueChange = { price = it.filter(Char::isDigit) }, label = { Text("Harga (Rp)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val l = lots.toIntOrNull() ?: 10
                    val p = price.toDoubleOrNull() ?: 100.0
                    onSubmit(ticker, company, l, p)
                },
                colors = ButtonDefaults.buttonColors(containerColor = BullGreen, contentColor = TextInverse)
            ) {
                Text("Konfirmasi", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal", color = TextSecondary)
            }
        }
    )
}
