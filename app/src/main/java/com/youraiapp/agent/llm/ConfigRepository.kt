package com.youraiapp.agent.llm

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import android.content.Context
import com.youraiapp.agent.models.AgentConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.configDataStore: DataStore<Preferences> by preferencesDataStore(name = "agent_config")

class ConfigRepository(private val context: Context) {

    companion object {
        private val BASE_URL_KEY = stringPreferencesKey("base_url")
        private val API_KEY_KEY = stringPreferencesKey("api_key")
        private val MODEL_KEY = stringPreferencesKey("model")
    }

    val config: Flow<AgentConfig> = context.configDataStore.data.map { prefs ->
        AgentConfig(
            baseUrl = prefs[BASE_URL_KEY] ?: "https://api.openai.com",
            apiKey = prefs[API_KEY_KEY] ?: "",
            model = prefs[MODEL_KEY] ?: "gpt-4o"
        )
    }

    suspend fun saveConfig(config: AgentConfig) {
        context.configDataStore.edit { prefs ->
            prefs[BASE_URL_KEY] = config.baseUrl
            prefs[API_KEY_KEY] = config.apiKey
            prefs[MODEL_KEY] = config.model
        }
    }

    suspend fun getConfig(): AgentConfig = config.first()

    suspend fun clearApiKey() {
        context.configDataStore.edit { prefs ->
            prefs.remove(API_KEY_KEY)
        }
    }
}
