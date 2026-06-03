package com.youraiapp.config

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.youraiapp.agent.llm.ConfigRepository
import com.youraiapp.agent.models.AgentConfig
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ConfigUiState(
    val baseUrl: String = "https://api.openai.com",
    val apiKey: String = "",
    val model: String = "gpt-4o",
    val isSaving: Boolean = false,
    val saveMessage: String? = null
)

@HiltViewModel
class ConfigViewModel @Inject constructor(
    private val configRepository: ConfigRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ConfigUiState())
    val uiState: StateFlow<ConfigUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            configRepository.config.collect { config ->
                _uiState.update {
                    it.copy(
                        baseUrl = config.baseUrl,
                        apiKey = config.apiKey,
                        model = config.model
                    )
                }
            }
        }
    }

    fun updateBaseUrl(url: String) {
        _uiState.update { it.copy(baseUrl = url) }
    }

    fun updateApiKey(key: String) {
        _uiState.update { it.copy(apiKey = key) }
    }

    fun updateModel(model: String) {
        _uiState.update { it.copy(model = model) }
    }

    fun save() {
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            val state = _uiState.value
            configRepository.saveConfig(
                AgentConfig(
                    baseUrl = state.baseUrl,
                    apiKey = state.apiKey,
                    model = state.model
                )
            )
            _uiState.update { it.copy(isSaving = false, saveMessage = "Settings saved") }
        }
    }

    fun clearMessage() {
        _uiState.update { it.copy(saveMessage = null) }
    }
}
