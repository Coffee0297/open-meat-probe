package io.github.coffee0297.openmeatprobe.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.coffee0297.openmeatprobe.cook.DeviceStore
import kotlinx.coroutines.flow.first

internal val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/** The remembered thermometer address lives in app-private DataStore and is never shared or logged. */
class DataStoreDeviceStore(private val context: Context) : DeviceStore {
    private val key = stringPreferencesKey("last_device")

    override suspend fun lastDevice(): String? = context.settingsStore.data.first()[key]

    override suspend fun setLastDevice(address: String?) {
        context.settingsStore.edit { if (address == null) it.remove(key) else it[key] = address }
    }
}
