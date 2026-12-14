package com.writingstudio.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.writingstudio.domain.model.AppSettings
import com.writingstudio.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import java.io.IOException

val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/**
 * DataStore(Preferences)에 설정 전체를 JSON 한 덩어리로 저장한다.
 * 새 설정 항목이 생겨도 기본값으로 읽히고, 백업 파일(settings/settings.json)과 형식이 같다.
 */
class SettingsRepositoryImpl(private val dataStore: DataStore<Preferences>) : SettingsRepository {

    override val settings: Flow<AppSettings> = dataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { prefs -> decode(prefs[KEY]) }
        .distinctUntilChanged()

    override suspend fun current(): AppSettings = settings.first()

    override suspend fun update(transform: (AppSettings) -> AppSettings) {
        dataStore.edit { prefs -> prefs[KEY] = encode(transform(decode(prefs[KEY]))) }
    }

    override suspend fun replace(settings: AppSettings) {
        dataStore.edit { prefs -> prefs[KEY] = encode(settings) }
    }

    companion object {
        private val KEY = stringPreferencesKey("app_settings_json")

        val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            coerceInputValues = true
            prettyPrint = false
        }

        fun encode(settings: AppSettings): String = json.encodeToString(AppSettings.serializer(), settings)

        fun decode(raw: String?): AppSettings =
            if (raw.isNullOrBlank()) {
                AppSettings()
            } else {
                runCatching { json.decodeFromString(AppSettings.serializer(), raw) }.getOrDefault(AppSettings())
            }
    }
}
