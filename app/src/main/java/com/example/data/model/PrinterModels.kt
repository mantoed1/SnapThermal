package com.example.data.model

enum class PaperWidth(
  val mm: Int,
  val printableMm: Int,
  val dotWidth: Int,
) {
  MM_58(mm = 58, printableMm = 48, dotWidth = 384),
  MM_80(mm = 80, printableMm = 72, dotWidth = 576),
}

enum class ConnectionType {
  BLUETOOTH,
  USB,
}

enum class DitheringMode {
  FLOYD_STEINBERG,
  THRESHOLD,
}

enum class PrintDensity {
  LIGHT,
  MEDIUM,
  DARK,
}

enum class FlashMode {
  OFF,
  AUTO,
  ON,
}

enum class CaptureAspect(val label: String, val ratio: Float) {
  RATIO_3_4("3:4", 3f / 4f),
  RATIO_1_1("1:1", 1f),
}

enum class CaptureTimer(val seconds: Int, val shortLabel: String) {
  OFF(0, "Off"),
  SEC_3(3, "3s"),
  SEC_5(5, "5s"),
  SEC_10(10, "10s"),
}

data class PrinterDevice(
  val id: String,
  val name: String,
  val connectionType: ConnectionType,
  val isPaired: Boolean = false,
  val isAttached: Boolean = false,
  val subtitle: String = "",
)

data class PrinterSettings(
  val connectionType: ConnectionType = ConnectionType.BLUETOOTH,
  val selectedDeviceId: String? = null,
  val selectedDeviceName: String? = null,
  val paperWidth: PaperWidth = PaperWidth.MM_58,
  val ditheringMode: DitheringMode = DitheringMode.FLOYD_STEINBERG,
  val printDensity: PrintDensity = PrintDensity.MEDIUM,
  val feedLines: Int = 3,
  val autoCut: Boolean = false,
  val captureTimer: CaptureTimer = CaptureTimer.OFF,
)

sealed interface PrinterConnectionState {
  data object Disconnected : PrinterConnectionState
  data class Connecting(val deviceName: String) : PrinterConnectionState
  data class Connected(val device: PrinterDevice) : PrinterConnectionState
  data class Error(val message: String) : PrinterConnectionState
}

sealed interface PrintJobState {
  data object Idle : PrintJobState
  data object Printing : PrintJobState
  data class Success(val deviceName: String) : PrintJobState
  data class Error(val message: String) : PrintJobState
}
