package com.darmasr.charity.ui.viewmodels

import androidx.lifecycle.ViewModel
import com.darmasr.charity.data.sync.ExportManager
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    val exportManager: ExportManager
) : ViewModel()