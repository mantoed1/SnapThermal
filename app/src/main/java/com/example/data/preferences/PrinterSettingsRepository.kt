package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.CaptureTimer
import com.example.data.model.ConnectionType
import com.example.data.model.DitheringMode
import com.example.data.model.PaperWidth
import com.example.data.model.PrintDensity
import com.example.data.model.PrinterSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.printerDataStore: DataStore<Preferences> by preferencesDataStore(
  name = "snap_thermal_printer_settings"
)

class PrinterSettingsRepository(private val context: Context) {

  private object Keys {
    val CONNECTION_TYPE = stringPreferencesKey("connection_type")
    val DEVICE_ID = stringPreferencesKey("device_id")
    val DEVICE_NAME = stringPreferencesKey("device_name")
    val PAPER_WIDTH = stringPreferencesKey("paper_width")
    val DITHERING_MODE = stringPreferencesKey("dithering_mode")
    val PRINT_DENSITY = stringPreferencesKey("print_density")
    val FEED_LINES = intPreferencesKey("feed_lines")
    val AUTO_CUT = booleanPreferencesKey("auto_cut")
    val CAPTURE_TIMER = stringPreferencesKey("capture_timer")
  }

  val settingsFlow: Flow<PrinterSettings> = context.printerDataStore.data.map { prefs ->
    PrinterSettings(
      connectionType = prefs[Keys.CONNECTION_TYPE]?.let {
        runCatching { ConnectionType.valueOf(it) }.getOrNull()
      } ?: ConnectionType.BLUETOOTH,
      selectedDeviceId = prefs[Keys.DEVICE_ID],
      selectedDeviceName = prefs[Keys.DEVICE_NAME],
      paperWidth = prefs[Keys.PAPER_WIDTH]?.let {
        runCatching { PaperWidth.valueOf(it) }.getOrNull()
      } ?: PaperWidth.MM_58,
      ditheringMode = prefs[Keys.DITHERING_MODE]?.let {
        runCatching { DitheringMode.valueOf(it) }.getOrNull()
      } ?: DitheringMode.FLOYD_STEINBERG,
      printDensity = prefs[Keys.PRINT_DENSITY]?.let {
        runCatching { PrintDensity.valueOf(it) }.getOrNull()
      } ?: PrintDensity.MEDIUM,
      feedLines = (prefs[Keys.FEED_LINES] ?: 3).coerceIn(0, 5),
      autoCut = prefs[Keys.AUTO_CUT] ?: false,
      captureTimer = prefs[Keys.CAPTURE_TIMER]?.let {
        runCatching { CaptureTimer.valueOf(it) }.getOrNull()
      } ?: CaptureTimer.OFF,
    )
  }

  suspend fun updateConnectionType(type: ConnectionType) {
    context.printerDataStore.edit { it[Keys.CONNECTION_TYPE] = type.name }
  }

  suspend fun saveConnectedPrinter(
    type: ConnectionType,
    id: String,
    name: String,
  ) {
    context.printerDataStore.edit { prefs ->
      prefs[Keys.CONNECTION_TYPE] = type.name
      prefs[Keys.DEVICE_ID] = id
      prefs[Keys.DEVICE_NAME] = name
    }
  }

  suspend fun clearSavedPrinter() {
    context.printerDataStore.edit { prefs ->
      prefs.remove(Keys.DEVICE_ID)
      prefs.remove(Keys.DEVICE_NAME)
    }
  }

  suspend fun updateSelectedPrinter(id: String?, name: String?) {
    context.printerDataStore.edit { prefs ->
      if (id == null || name == null) {
        prefs.remove(Keys.DEVICE_ID)
        prefs.remove(Keys.DEVICE_NAME)
      } else {
        prefs[Keys.DEVICE_ID] = id
        prefs[Keys.DEVICE_NAME] = name
      }
    }
  }

  suspend fun updatePaperWidth(paperWidth: PaperWidth) {
    context.printerDataStore.edit { prefs ->
      prefs[Keys.PAPER_WIDTH] = paperWidth.name
      if (paperWidth == PaperWidth.MM_58) {
        prefs[Keys.AUTO_CUT] = false
      }
    }
  }

  suspend fun updateDitheringMode(mode: DitheringMode) {
    context.printerDataStore.edit { it[Keys.DITHERING_MODE] = mode.name }
  }

  suspend fun updatePrintDensity(density: PrintDensity) {
    context.printerDataStore.edit { it[Keys.PRINT_DENSITY] = density.name }
  }

  suspend fun updateFeedLines(lines: Int) {
    context.printerDataStore.edit { it[Keys.FEED_LINES] = lines.coerceIn(0, 5) }
  }

  suspend fun updateAutoCut(enabled: Boolean) {
    context.printerDataStore.edit { it[Keys.AUTO_CUT] = enabled }
  }

  suspend fun updateCaptureTimer(timer: CaptureTimer) {
    context.printerDataStore.edit { it[Keys.CAPTURE_TIMER] = timer.name }
  }
}
