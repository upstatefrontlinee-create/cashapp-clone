package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.WalletRepository
import com.example.firebase.configureAppCheck
import com.example.firebase.signOut
import com.example.model.P2pStatus
import com.example.model.UiState
import com.example.ui.ActivityAndAiScreen
import com.example.ui.AuthScreen
import com.example.ui.CardStudioScreen
import com.example.ui.MoneyPadScreen
import com.example.ui.WalletBucketsScreen
import com.example.ui.theme.CashAppkTheme
import com.example.ui.theme.MintContainer
import com.example.ui.theme.NeonMint
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.AiStrategistViewModel
import com.example.viewmodel.WalletViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // STEP 1: Configure App Check with launch intent before any UI, ViewModels, or Firebase operations.
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        setContent {
            CashAppkTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = ObsidianBg) {
                    CashAppkRoot()
                }
            }
        }
    }
}

private enum class CashTab(
    val titleRes: Int,
    val icon: ImageVector,
    val tag: String
) {
    WALLET(R.string.nav_wallet, Icons.Filled.AccountBalanceWallet, "nav_wallet"),
    CARD(R.string.nav_card, Icons.Filled.CreditCard, "nav_card"),
    PAY(R.string.nav_pad, Icons.Filled.AttachMoney, "nav_pay"),
    ACTIVITY(R.string.nav_activity, Icons.Filled.ReceiptLong, "nav_activity")
}

@Composable
fun CashAppkRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            CashAppkHomeShell(
                currentUserId = user.uid,
                displayName = user.displayName
            )
        }
    }
}

@Composable
private fun CashAppkHomeShell(
    currentUserId: String,
    displayName: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val walletViewModel: WalletViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                WalletViewModel(WalletRepository(db), currentUserId)
            }
        }
    )

    val aiViewModel: AiStrategistViewModel = viewModel(
        key = "ai_$currentUserId",
        factory = viewModelFactory {
            initializer { AiStrategistViewModel() }
        }
    )

    LaunchedEffect(currentUserId) {
        walletViewModel.ensureInitialized(displayName)
    }

    val profileState by walletViewModel.profileState.collectAsStateWithLifecycle()
    val transactionsState by walletViewModel.transactionsState.collectAsStateWithLifecycle()
    val bucketsState by walletViewModel.bucketsState.collectAsStateWithLifecycle()
    val cardState by walletViewModel.cardState.collectAsStateWithLifecycle()
    val iousState by walletViewModel.iousState.collectAsStateWithLifecycle()
    val contactsState by walletViewModel.contactsState.collectAsStateWithLifecycle()
    val p2pState by walletViewModel.p2pTransfersState.collectAsStateWithLifecycle()
    val actionMessage by walletViewModel.actionMessage.collectAsStateWithLifecycle()
    val isBusy by walletViewModel.isBusy.collectAsStateWithLifecycle()
    val lookedUpHandle by walletViewModel.lookedUpHandle.collectAsStateWithLifecycle()
    val aiUiState by aiViewModel.uiState.collectAsStateWithLifecycle()

    val profile = (profileState as? UiState.Success)?.data
    val transactions = (transactionsState as? UiState.Success)?.data.orEmpty()
    val buckets = (bucketsState as? UiState.Success)?.data.orEmpty()
    val cardConfig = (cardState as? UiState.Success)?.data
    val ious = (iousState as? UiState.Success)?.data.orEmpty()
    val contacts = (contactsState as? UiState.Success)?.data.orEmpty()
    val p2pTransfers = (p2pState as? UiState.Success)?.data.orEmpty()

    val pendingCount = remember(p2pTransfers, currentUserId) {
        p2pTransfers.count {
            it.recipientUid == currentUserId &&
                (it.parsedStatus() == P2pStatus.PENDING_CLAIM || it.parsedStatus() == P2pStatus.PENDING_PAYMENT)
        }
    }

    var currentTab by remember { mutableStateOf(CashTab.PAY) }
    val snackbarHostState = remember { SnackbarHostState() }

    BackHandler(enabled = currentTab != CashTab.PAY) {
        currentTab = CashTab.PAY
    }

    LaunchedEffect(actionMessage) {
        val msg = actionMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            walletViewModel.clearMessage()
        }
    }

    LaunchedEffect(profileState) {
        val err = (profileState as? UiState.Error)?.message
        if (!err.isNullOrBlank()) {
            snackbarHostState.showSnackbar(err)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = ObsidianBg,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = ObsidianSurface) {
                        CashTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    if (tab == CashTab.ACTIVITY && pendingCount > 0) {
                                        BadgedBox(badge = { Badge { Text(pendingCount.toString()) } }) {
                                            Icon(tab.icon, contentDescription = stringResource(tab.titleRes))
                                        }
                                    } else {
                                        Icon(tab.icon, contentDescription = stringResource(tab.titleRes))
                                    }
                                },
                                label = { Text(stringResource(tab.titleRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = NeonMint,
                                    selectedTextColor = NeonMint,
                                    indicatorColor = MintContainer,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                ),
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(containerColor = ObsidianSurface) {
                        CashTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    if (tab == CashTab.ACTIVITY && pendingCount > 0) {
                                        BadgedBox(badge = { Badge { Text(pendingCount.toString()) } }) {
                                            Icon(tab.icon, contentDescription = stringResource(tab.titleRes))
                                        }
                                    } else {
                                        Icon(tab.icon, contentDescription = stringResource(tab.titleRes))
                                    }
                                },
                                label = { Text(stringResource(tab.titleRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = NeonMint,
                                    selectedTextColor = NeonMint,
                                    indicatorColor = MintContainer,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                ),
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (currentTab) {
                        CashTab.PAY -> MoneyPadScreen(
                            profile = profile,
                            buckets = buckets,
                            contacts = contacts,
                            lookedUpHandle = lookedUpHandle,
                            isBusy = isBusy,
                            onLookupCashtag = walletViewModel::lookupRecipientHandle,
                            onUpdateCashtag = walletViewModel::updateCashtag,
                            onSendOrRequestP2p = walletViewModel::sendOrRequestP2p,
                            onRecordBudget = walletViewModel::recordBudgetEntry,
                            onSignOut = { signOut(credentialManager, scope) }
                        )

                        CashTab.WALLET -> WalletBucketsScreen(
                            profile = profile,
                            buckets = buckets,
                            isBusy = isBusy,
                            onTopUpBalance = walletViewModel::topUpVirtualBalance,
                            onUpdateRoundUpSettings = walletViewModel::updateRoundUpSettings,
                            onCreateBucket = walletViewModel::createBucket,
                            onTransferBucket = walletViewModel::transferToBucket,
                            onDeleteBucket = walletViewModel::deleteBucket,
                            onCreateSplitBill = walletViewModel::createSplitBill
                        )

                        CashTab.CARD -> CardStudioScreen(
                            profile = profile,
                            cardConfig = cardConfig,
                            isBusy = isBusy,
                            onSaveCard = walletViewModel::saveCardConfig
                        )

                        CashTab.ACTIVITY -> ActivityAndAiScreen(
                            currentUid = currentUserId,
                            profile = profile,
                            transfers = p2pTransfers,
                            transactions = transactions,
                            ious = ious,
                            buckets = buckets,
                            aiUiState = aiUiState,
                            isBusy = isBusy,
                            onClaimP2p = walletViewModel::claimIncomingP2pSend,
                            onPayRequest = walletViewModel::payIncomingP2pRequest,
                            onDeclineOrCancel = walletViewModel::declineOrCancelP2pTransfer,
                            onMarkExternalSettled = walletViewModel::markExternalRequestSettled,
                            onSettleIou = walletViewModel::settleIou,
                            onAskAi = { q ->
                                aiViewModel.askStrategist(
                                    question = q,
                                    profile = profile,
                                    buckets = buckets,
                                    transactions = transactions,
                                    transfers = p2pTransfers,
                                    ious = ious
                                )
                            },
                            onResetAi = aiViewModel::reset
                        )
                    }
                }
            }
        }
    }
}
