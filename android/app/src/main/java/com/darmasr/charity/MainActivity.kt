package com.darmasr.charity

import android.content.Context
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.darmasr.charity.data.local.SharedPreferencesHandler
import com.darmasr.charity.data.repository.StaffRepository
import com.darmasr.charity.ui.navigationi.NavigationController
import com.darmasr.charity.ui.theme.CharityAdminTheme
import com.darmasr.charity.ui.viewmodels.AuthViewModel
import com.darmasr.charity.ui.viewmodels.LoadDataViewModel
import com.darmasr.charity.util.LocaleHelper
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Main Activity for the Charity Administration App
 *
 * UPDATED:
 * - Added StaffRepository for real-time staff listener
 * - Added RTL support for Arabic using CompositionLocalProvider
 *
 * Handles:
 * - Locale/Language setup with RTL support
 * - Theme initialization
 * - Auth state management
 * - Auto-refresh lifecycle
 * - Real-time staff listener
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val loadDataViewModel: LoadDataViewModel by viewModels()
    private val authViewModel: AuthViewModel by viewModels()

    // Inject StaffRepository for real-time listener
    @Inject
    lateinit var staffRepository: StaffRepository

    @Inject
    lateinit var sharedPreferencesHandler: SharedPreferencesHandler

    override fun attachBaseContext(newBase: Context) {
        // Apply saved language preference
        super.attachBaseContext(LocaleHelper.onAttach(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        FirebaseDebugUtil.checkFirebaseSetup()

        // Start real-time staff listener if user is logged in
        startStaffListenerIfLoggedIn()

        try {
            setContent {
                // ✅ FIX: Determine layout direction based on current language
                val layoutDirection = if (LocaleHelper.isArabic(this)) {
                    LayoutDirection.Rtl
                } else {
                    LayoutDirection.Ltr
                }

                // ✅ FIX: Wrap entire app with CompositionLocalProvider for RTL
                CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
                    // ✅ Dark mode: observe theme preference
                    val themeMode by sharedPreferencesHandler.themeModeFlow.collectAsState(initial = "system")

                    CharityAdminTheme(themeMode = themeMode) {
                        val lifecycleOwner = LocalLifecycleOwner.current

                        // Handle app lifecycle for auto-refresh
                        LaunchedEffect(Unit) {
                            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                                // App in foreground - enable auto refresh
                                loadDataViewModel.setAutoRefresh(true)

                                // Ensure staff listener is active when app is in foreground
                                startStaffListenerIfLoggedIn()
                            }
                        }

                        // Stop refresh when app goes to background
                        androidx.compose.runtime.DisposableEffect(Unit) {
                            onDispose {
                                loadDataViewModel.setAutoRefresh(false)
                            }
                        }

                        Scaffold(modifier = Modifier.fillMaxSize()) { paddingValues ->
                            Box(modifier = Modifier.padding(paddingValues)) {
                                NavigationController()
                            }
                        }
                    }
                }
            }
        } catch (ex: Exception) {
            ex.printStackTrace()
            Toast.makeText(this, ex.message, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onResume() {
        super.onResume()
        // Re-start listener when app resumes
        startStaffListenerIfLoggedIn()
    }

    override fun onDestroy() {
        super.onDestroy()
        // Stop listener when activity is destroyed
        staffRepository.stopCurrentStaffListener()
    }

    /**
     * Start the real-time staff listener if user is logged in
     * This ensures staff role/branch changes are reflected immediately
     */
    private fun startStaffListenerIfLoggedIn() {
        try {
            staffRepository.startCurrentStaffListener()
        } catch (e: Exception) {
            // Ignore - listener will start after login
        }
    }
}