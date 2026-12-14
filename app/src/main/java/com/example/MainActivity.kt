package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VideoCall
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.core.FirebaseSafe
import com.example.core.UserPreferences
import com.example.core.configureAppCheck
import com.example.data.repository.observeAuthUser
import com.example.data.repository.signOut
import com.example.ui.NegmViewModel
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CallerIdScreen
import com.example.ui.screens.CallsAndContactsScreen
import com.example.ui.screens.DialerScreen
import com.example.ui.screens.MessengerScreen
import com.example.ui.screens.NegmAiScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VoipAndVoiceStudioScreen
import com.example.ui.theme.NegmConnectTheme
import kotlinx.coroutines.launch

object NegmRoutes {
    const val DIALER = "dialer"
    const val CALLS = "calls"
    const val SHIELD = "shield"
    const val VOIP = "voip"
    const val MESSAGES = "messages"
    const val AI = "ai"
    const val SETTINGS = "settings"
}

private data class NavDestinationItem(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector
)

class MainActivity : ComponentActivity() {
    private var pendingDialNumber by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Required App Check configuration before UI, ViewModels, or Firebase operations
        configureAppCheck(this, intent)
        extractDialUri(intent)
        enableEdgeToEdge()

        setContent {
            val prefs = remember { UserPreferences(applicationContext) }
            val settings by prefs.settingsFlow.collectAsStateWithLifecycle(
                initialValue = com.example.core.NegmSettings()
            )
            val isArabic = settings.languageCode == "ar"
            val scope = rememberCoroutineScope()

            NegmConnectTheme(
                darkTheme = settings.darkMode,
                isArabic = isArabic
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    NegmAppRoot(
                        isArabic = isArabic,
                        initialDialNumber = pendingDialNumber,
                        onToggleLanguage = {
                            scope.launch {
                                prefs.setLanguage(if (isArabic) "en" else "ar")
                            }
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        extractDialUri(intent)
    }

    private fun extractDialUri(intent: Intent?) {
        val data = intent?.data
        if (data != null && data.scheme == "tel") {
            pendingDialNumber = data.schemeSpecificPart
        }
    }
}

@Composable
fun NegmAppRoot(
    isArabic: Boolean,
    initialDialNumber: String?,
    onToggleLanguage: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val authUser by remember(context) { observeAuthUser(context) }
        .collectAsStateWithLifecycle(initialValue = FirebaseSafe.getAuthOrNull(context)?.currentUser)

    var localModeEntered by remember { mutableStateOf(false) }

    if (authUser == null && !localModeEntered) {
        AuthScreen(
            isArabic = isArabic,
            onToggleLanguage = onToggleLanguage,
            onAuthSuccess = {},
            onEnterLocalMode = { localModeEntered = true }
        )
    } else {
        val uid = authUser?.uid ?: "local_device_user"
        key(uid) {
            val viewModel: NegmViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY])
                        NegmViewModel(app, uid)
                    }
                }
            )
            LaunchedEffect(initialDialNumber) {
                if (!initialDialNumber.isNullOrBlank()) {
                    viewModel.setDialInput(initialDialNumber)
                }
            }
            NegmMainShell(
                viewModel = viewModel,
                onSignOut = {
                    localModeEntered = false
                    signOut(context, credentialManager, scope)
                }
            )
        }
    }
}

@Composable
private fun NegmMainShell(
    viewModel: NegmViewModel,
    onSignOut: () -> Unit
) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: NegmRoutes.DIALER
    val snackbarHostState = remember { SnackbarHostState() }
    val banner by viewModel.statusBanner.collectAsStateWithLifecycle()

    var pendingLookup by remember { mutableStateOf("") }
    var pendingVoipPeer by remember { mutableStateOf("") }

    LaunchedEffect(banner) {
        if (!banner.isNullOrBlank()) {
            snackbarHostState.showSnackbar(banner!!)
            viewModel.clearBanner()
        }
    }

    val destinations = remember {
        listOf(
            NavDestinationItem(NegmRoutes.DIALER, R.string.nav_dialer, Icons.Default.Dialpad),
            NavDestinationItem(NegmRoutes.CALLS, R.string.nav_calls, Icons.Default.Contacts),
            NavDestinationItem(NegmRoutes.SHIELD, R.string.nav_caller_id, Icons.Default.Shield),
            NavDestinationItem(NegmRoutes.VOIP, R.string.nav_voip, Icons.Default.VideoCall),
            NavDestinationItem(NegmRoutes.MESSAGES, R.string.nav_messages, Icons.Default.ChatBubble),
            NavDestinationItem(NegmRoutes.AI, R.string.nav_ai, Icons.Default.AutoAwesome),
            NavDestinationItem(NegmRoutes.SETTINGS, R.string.nav_settings, Icons.Default.Settings)
        )
    }

    fun navigateTo(route: String) {
        navController.navigate(route) {
            popUpTo(NegmRoutes.DIALER) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 680.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        destinations.forEach { dest ->
                            NavigationBarItem(
                                selected = currentRoute == dest.route,
                                onClick = { navigateTo(dest.route) },
                                icon = { Icon(dest.icon, contentDescription = stringResource(dest.labelRes)) },
                                label = { Text(stringResource(dest.labelRes), maxLines = 1) },
                                modifier = Modifier.testTag("nav_${dest.route}")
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
                    NavigationRail {
                        destinations.forEach { dest ->
                            NavigationRailItem(
                                selected = currentRoute == dest.route,
                                onClick = { navigateTo(dest.route) },
                                icon = { Icon(dest.icon, contentDescription = stringResource(dest.labelRes)) },
                                label = { Text(stringResource(dest.labelRes)) }
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = NegmRoutes.DIALER,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(NegmRoutes.DIALER) {
                        DialerScreen(
                            viewModel = viewModel,
                            onLookupNumber = { num ->
                                pendingLookup = num
                                viewModel.lookupNumber(num)
                                navigateTo(NegmRoutes.SHIELD)
                            },
                            onStartVoipCall = { peer ->
                                pendingVoipPeer = peer
                                navigateTo(NegmRoutes.VOIP)
                            }
                        )
                    }
                    composable(NegmRoutes.CALLS) {
                        CallsAndContactsScreen(
                            viewModel = viewModel,
                            onLookupNumber = { num ->
                                pendingLookup = num
                                viewModel.lookupNumber(num)
                                navigateTo(NegmRoutes.SHIELD)
                            },
                            onDialNumber = { num ->
                                viewModel.setDialInput(num)
                                viewModel.placeCellularCall(num)
                            }
                        )
                    }
                    composable(NegmRoutes.SHIELD) {
                        CallerIdScreen(
                            viewModel = viewModel,
                            initialLookupQuery = pendingLookup
                        )
                    }
                    composable(NegmRoutes.VOIP) {
                        VoipAndVoiceStudioScreen(
                            viewModel = viewModel,
                            initialPeerId = pendingVoipPeer
                        )
                    }
                    composable(NegmRoutes.MESSAGES) {
                        MessengerScreen(
                            viewModel = viewModel,
                            onAskAi = { prompt, label ->
                                viewModel.runAiTask(prompt, label)
                                navigateTo(NegmRoutes.AI)
                            }
                        )
                    }
                    composable(NegmRoutes.AI) {
                        NegmAiScreen(viewModel = viewModel)
                    }
                    composable(NegmRoutes.SETTINGS) {
                        SettingsScreen(
                            viewModel = viewModel,
                            onSignOut = onSignOut
                        )
                    }
                }
            }
        }
    }
}
