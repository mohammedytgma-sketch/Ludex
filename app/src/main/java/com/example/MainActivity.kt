package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.imageLoader
import com.example.data.ads.StartIoAdManager
import com.example.data.ai.GeminiGameService
import com.example.data.local.LudexDatabase
import com.example.data.local.ThemePreferences
import com.example.data.remote.FirestoreCommunityRepository
import com.example.data.remote.FirestoreGameRepository
import com.example.data.remote.StudioNewsService
import com.example.data.repository.GameRepository
import com.example.ui.LudexApp
import com.example.ui.LudexViewModel
import com.example.ui.auth.signOut
import com.example.ui.screens.AuthScreen
import com.example.ui.theme.LudexTheme
import com.example.ui.theme.ThemeMode
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before UI or ViewModels.
        configureAppCheck(this, intent)

        // STEP 2: Enable full edge-to-edge drawing.
        enableEdgeToEdge()

        // STEP 3: Initialize Start.io SDK (splash ads disabled).
        StartIoAdManager.initialize(this)

        setContent {
            LudexRoot()
        }
    }
}

@Composable
private fun LudexRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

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
        LudexTheme(themeMode = ThemeMode.DARK) {
            AuthScreen(
                onAuthSuccess = { currentUser = Firebase.auth.currentUser }
            )
        }
    } else {
        val uid = user.uid
        val displayName = user.displayName?.takeIf { it.isNotBlank() } ?: "Player"
        val userEmail = user.email.orEmpty()
        val userPhotoUrl = user.photoUrl?.toString()
        key(uid) {
            val viewModel: LudexViewModel = viewModel(
                key = uid,
                factory = remember(uid) {
                    val appContext = context.applicationContext
                    val db = FirebaseFirestore.getInstance(
                        appContext.getString(R.string.firestore_database_id)
                    )
                    val repository = GameRepository(
                        dao = LudexDatabase.getInstance(appContext).gameDao(),
                        aiService = GeminiGameService(),
                        cloudRepo = FirestoreGameRepository(db)
                    )
                    val communityRepository = FirestoreCommunityRepository(db)
                    val studioNewsService = StudioNewsService(appContext)
                    val themePreferences = ThemePreferences(appContext)
                    LudexViewModel.Factory(
                        repository = repository,
                        themePreferences = themePreferences,
                        currentUserDisplayName = displayName,
                        currentUserEmail = userEmail,
                        currentUserPhotoUrl = userPhotoUrl,
                        currentUserId = uid,
                        communityRepository = communityRepository,
                        studioNewsService = studioNewsService,
                        isSignedIn = true,
                        onClearImageCache = {
                            val loader = appContext.imageLoader
                            loader.memoryCache?.clear()
                            loader.diskCache?.clear()
                        }
                    )
                }
            )
            LudexApp(
                viewModel = viewModel,
                onSignOut = {
                    signOut(
                        credentialManager = CredentialManager.create(context),
                        scope = scope,
                        onSignOutComplete = { currentUser = null }
                    )
                }
            )
        }
    }
}
