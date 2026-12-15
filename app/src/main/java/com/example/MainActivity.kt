package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.signOutUser
import com.example.data.SocietyRepository
import com.example.data.UiState
import com.example.notifications.NotificationHelper
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CustomerPortalScreen
import com.example.ui.screens.SocietyOnboardingScreen
import com.example.ui.theme.SocietyPayTheme
import com.example.viewmodel.SocietyViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        NotificationHelper.ensureChannel(this)
        setContent {
            SocietyPayTheme {
                AppContent()
            }
        }
    }
}

@Composable
fun AppContent() {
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
        val uid = user.uid
        val email = (user.email ?: "member@gmail.com").trim().lowercase(Locale.US)
        val displayName = user.displayName?.takeIf { it.isNotBlank() } ?: email.substringBefore("@")
        key(uid) {
            AuthenticatedShell(
                currentUserId = uid,
                currentUserEmail = email,
                currentDisplayName = displayName,
                onSignedOut = { currentUser = null }
            )
        }
    }
}

@Composable
private fun AuthenticatedShell(
    currentUserId: String,
    currentUserEmail: String,
    currentDisplayName: String,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: SocietyViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                SocietyViewModel(
                    repository = SocietyRepository(db),
                    currentUserId = currentUserId,
                    currentUserEmail = currentUserEmail,
                    currentDisplayName = currentDisplayName
                )
            }
        }
    )

    val uiState by viewModel.dashboardState.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    var showSwitcher by remember { mutableStateOf(false) }

    val handleSignOut: () -> Unit = {
        signOutUser(
            credentialManager = credentialManager,
            scope = scope,
            onSignOutComplete = onSignedOut
        )
    }

    when (val state = uiState) {
        is UiState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Syncing Society Ledger...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        is UiState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Unable to load workspace", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                    Button(onClick = handleSignOut) {
                        Text("Sign out & Retry")
                    }
                }
            }
        }

        is UiState.Success -> {
            val bundle = state.data
            val activeSociety = bundle.activeSociety
            if (activeSociety == null || showSwitcher) {
                SocietyOnboardingScreen(
                    userEmail = currentUserEmail,
                    displayName = currentDisplayName,
                    memberships = bundle.memberships,
                    pendingInvites = bundle.pendingInvites,
                    isBusy = isBusy,
                    statusMessage = statusMessage,
                    canNavigateBack = activeSociety != null,
                    onBack = { showSwitcher = false },
                    onClearMessage = { viewModel.clearStatusMessage() },
                    onCreateSociety = { name, currency, balance, target, unit ->
                        showSwitcher = false
                        viewModel.createSociety(name, currency, balance, target, unit)
                    },
                    onJoinByCode = { code, unit ->
                        showSwitcher = false
                        viewModel.joinSocietyByCode(code, unit)
                    },
                    onAcceptInvite = { invite ->
                        showSwitcher = false
                        viewModel.acceptInvite(invite)
                    },
                    onSelectMembership = { membership ->
                        showSwitcher = false
                        viewModel.switchSociety(membership)
                    },
                    onSignOut = handleSignOut
                )
            } else if (bundle.isAdmin) {
                AdminDashboardScreen(
                    bundle = bundle,
                    society = activeSociety,
                    viewModel = viewModel,
                    isBusy = isBusy,
                    statusMessage = statusMessage,
                    onOpenWorkspaceSwitcher = { showSwitcher = true },
                    onSignOut = handleSignOut
                )
            } else {
                CustomerPortalScreen(
                    bundle = bundle,
                    society = activeSociety,
                    viewModel = viewModel,
                    isBusy = isBusy,
                    statusMessage = statusMessage,
                    onOpenWorkspaceSwitcher = { showSwitcher = true },
                    onSignOut = handleSignOut
                )
            }
        }
    }
}
