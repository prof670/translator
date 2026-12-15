package com.nh4.translator

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.nh4.translator.model.SpeakerSide
import com.nh4.translator.ui.LoginScreen
import com.nh4.translator.ui.TranslatorScreen
import com.nh4.translator.ui.TranslatorViewModel
import com.nh4.translator.ui.theme.TraducteurNH4Theme

class MainActivity : ComponentActivity() {

    private val viewModel: TranslatorViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            TraducteurNH4Theme {
                val state by viewModel.uiState.collectAsState()
                var pendingMicSide by remember { mutableStateOf<SpeakerSide?>(null) }

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { granted ->
                    val side = pendingMicSide
                    pendingMicSide = null
                    if (granted && side != null) {
                        viewModel.onMicPressed(side)
                    }
                }

                if (!state.isLoggedIn) {
                    LoginScreen(
                        initialServerUrl = state.settings.serverUrl,
                        initialUsername = state.settings.username,
                        isLoading = state.isLoggingIn,
                        errorMessage = state.loginError,
                        onLoginClick = { url, user, pass ->
                            viewModel.login(url, user, pass)
                        }
                    )
                } else {
                    TranslatorScreen(
                        state = state,
                        onRequestMic = { side ->
                            val hasMic = ContextCompat.checkSelfPermission(
                                this,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasMic) {
                                viewModel.onMicPressed(side)
                            } else {
                                pendingMicSide = side
                                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        onMyInputChange = viewModel::updateMyInputText,
                        onSendTyped = viewModel::sendMyTypedMessage,
                        onSwapLanguages = viewModel::swapLanguages,
                        onToggleRotation = viewModel::toggleFaceToFaceRotation,
                        onSelectMyLang = { key -> viewModel.updateSettings { it.copy(myLangKey = key) } },
                        onSelectPartnerLang = { key -> viewModel.updateSettings { it.copy(partnerLangKey = key) } },
                        onPlayOrPause = viewModel::playOrTogglePause,
                        onStopAudio = viewModel::stopAudio,
                        onOpenHistory = { viewModel.setShowHistorySheet(true) },
                        onCloseHistory = { viewModel.setShowHistorySheet(false) },
                        onClearHistory = viewModel::clearHistory,
                        onOpenSettings = { viewModel.setShowSettingsSheet(true) },
                        onCloseSettings = { viewModel.setShowSettingsSheet(false) },
                        onUpdateSettings = viewModel::updateSettings,
                        onRefreshConfig = viewModel::refreshConfig,
                        onLogout = viewModel::logout
                    )
                }
            }
        }
    }
}
