package com.ihsan.app.ui.viewmodels

import androidx.lifecycle.ViewModel
import com.ihsan.app.data.sync.ExportManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    val exportManager: ExportManager
) : ViewModel()