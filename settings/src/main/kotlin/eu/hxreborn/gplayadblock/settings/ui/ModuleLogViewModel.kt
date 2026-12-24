package eu.hxreborn.gplayadblock.settings.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import eu.hxreborn.gplayadblock.settings.log.LogRead
import eu.hxreborn.gplayadblock.settings.log.ModuleLogReader
import eu.hxreborn.gplayadblock.settings.log.ModuleLogState
import eu.hxreborn.gplayadblock.settings.log.parseModuleLog
import eu.hxreborn.gplayadblock.settings.log.statusEntry
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

class ModuleLogViewModel(
    application: Application,
) : AndroidViewModel(application) {
    private val reader =
        ModuleLogReader(store = File(application.filesDir, "module-log-history.txt"))
    private val _state = MutableStateFlow(ModuleLogState())
    val state: StateFlow<ModuleLogState> = _state.asStateFlow()
    private var job: Job? = null

    fun clear() {
        viewModelScope.launch {
            job?.join()
            reader.clear()
            _state.value = ModuleLogState(loading = false)
        }
    }

    fun refresh() {
        if (job?.isActive == true) return
        job =
            viewModelScope.launch {
                _state.value = _state.value.copy(loading = true)
                _state.value =
                    when (val read = reader.read()) {
                        LogRead.Denied -> {
                            // A transient su failure must not wipe what is already shown.
                            if (_state.value.entries.isEmpty()) {
                                ModuleLogState(loading = false, denied = true)
                            } else {
                                _state.value.copy(loading = false)
                            }
                        }

                        is LogRead.Lines -> {
                            ModuleLogState(
                                loading = false,
                                entries =
                                    parseModuleLog(read.lines) + read.status.map(::statusEntry),
                            )
                        }
                    }
            }
    }
}
