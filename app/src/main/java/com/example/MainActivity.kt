package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoCall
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
import com.example.ui.screens.ContactsDirectoryScreen
import com.example.ui.screens.DialerScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MessengerScreen
import com.example.ui.screens.NegmAiScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SettingsSection
import com.example.ui.screens.VoipAndVoiceStudioScreen
import com.example.ui.theme.MetallicGold
import com.example.ui.theme.MetallicGoldDim
import com.example.ui.theme.NegmConnectTheme
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.launch

object NegmRoutes {
    const val HOME = "home"
    const val DIALER = "dialer"
    const val CONTACTS = "contacts"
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
                openDialerOnLaunch = !initialDialNumber.isNullOrBlank(),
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
    openDialerOnLaunch: Boolean,
    onSignOut: () -> Unit
) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: NegmRoutes.HOME
    val snackbarHostState = remember { SnackbarHostState() }
    val banner by viewModel.statusBanner.collectAsStateWithLifecycle()

    var pendingLookup by remember { mutableStateOf("") }
    var pendingVoipPeer by remember { mutableStateOf("") }
    var selectedContactId by remember { mutableStateOf<Long?>(null) }
    var initialSettingsSection by remember { mutableStateOf(SettingsSection.ROOT) }

    LaunchedEffect(banner) {
        if (!banner.isNullOrBlank()) {
            snackbarHostState.showSnackbar(banner!!)
            viewModel.clearBanner()
        }
    }

    LaunchedEffect(openDialerOnLaunch) {
        if (openDialerOnLaunch) {
            navController.navigate(NegmRoutes.DIALER) { launchSingleTop = true }
        }
    }

    val destinations = remember {
        listOf(
            NavDestinationItem(NegmRoutes.HOME, R.string.nav_home, Icons.Default.Home),
            NavDestinationItem(NegmRoutes.CONTACTS, R.string.nav_contacts, Icons.Default.Contacts),
            NavDestinationItem(NegmRoutes.VOIP, R.string.nav_voip, Icons.Default.VideoCall),
            NavDestinationItem(NegmRoutes.MESSAGES, R.string.nav_messages, Icons.Default.ChatBubble),
            NavDestinationItem(NegmRoutes.SETTINGS, R.string.nav_settings, Icons.Default.Settings)
        )
    }

    fun navigateTo(route: String) {
        if (route != NegmRoutes.CONTACTS) selectedContactId = null
        if (route != NegmRoutes.SETTINGS) initialSettingsSection = SettingsSection.ROOT
        navController.navigate(route) {
            popUpTo(NegmRoutes.HOME) { saveState = true }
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
                    NavigationBar(
                        containerColor = ObsidianSurface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        destinations.forEach { dest ->
                            NavigationBarItem(
                                selected = currentRoute == dest.route,
                                onClick = { navigateTo(dest.route) },
                                icon = { Icon(dest.icon, contentDescription = stringResource(dest.labelRes)) },
                                label = { Text(stringResource(dest.labelRes), maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MetallicGold,
                                    selectedTextColor = MetallicGold,
                                    indicatorColor = MetallicGoldDim,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                ),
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
                    NavigationRail(containerColor = ObsidianSurface) {
                        destinations.forEach { dest ->
                            NavigationRailItem(
                                selected = currentRoute == dest.route,
                                onClick = { navigateTo(dest.route) },
                                icon = { Icon(dest.icon, contentDescription = stringResource(dest.labelRes)) },
                                label = { Text(stringResource(dest.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MetallicGold,
                                    selectedTextColor = MetallicGold,
                                    indicatorColor = MetallicGoldDim,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                )
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = NegmRoutes.HOME,
                    enterTransition = { fadeIn(animationSpec = tween(220)) },
                    exitTransition = { fadeOut(animationSpec = tween(180)) },
                    modifier = Modifier.weight(1f)
                ) {
                    composable(NegmRoutes.HOME) {
                        HomeScreen(
                            viewModel = viewModel,
                            onOpenDialer = { navigateTo(NegmRoutes.DIALER) },
                            onOpenProfile = { contact ->
                                selectedContactId = contact.id
                                navigateTo(NegmRoutes.CONTACTS)
                            },
                            onOpenSettingsAccount = {
                                initialSettingsSection = SettingsSection.MY_ACCOUNT
                                navigateTo(NegmRoutes.SETTINGS)
                            },
                            onLookupNumber = { num ->
                                pendingLookup = num
                                viewModel.lookupNumber(num)
                                navigateTo(NegmRoutes.SHIELD)
                            },
                            onStartVoip = { peer ->
                                pendingVoipPeer = peer
                                navigateTo(NegmRoutes.VOIP)
                            },
                            onOpenShield = { navigateTo(NegmRoutes.SHIELD) },
                            onOpenAi = { navigateTo(NegmRoutes.AI) }
                        )
                    }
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
                    composable(NegmRoutes.CONTACTS) {
                        ContactsDirectoryScreen(
                            viewModel = viewModel,
                            selectedContactId = selectedContactId,
                            onSelectContact = { selectedContactId = it },
                            onCallNumber = { num -> viewModel.placeCellularCall(num) },
                            onVideoCallPeer = { peer ->
                                pendingVoipPeer = peer
                                navigateTo(NegmRoutes.VOIP)
                            },
                            onMessageContact = { contact ->
                                viewModel.openOrCreateDirectChat(contact.displayName, contact.phoneNumber) {
                                    navigateTo(NegmRoutes.MESSAGES)
                                }
                            },
                            onLookupNumber = { num ->
                                pendingLookup = num
                                viewModel.lookupNumber(num)
                                navigateTo(NegmRoutes.SHIELD)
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
                            initialSection = initialSettingsSection,
                            onSignOut = onSignOut
                        )
                    }
                }
            }
        }
    }
}
