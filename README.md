# SnapThermal

**SnapThermal** adalah aplikasi kamera instan Android ringan berbasis **zero-storage** yang dirancang untuk memotret dan langsung mencetak foto ke printer termal **Bluetooth Classic** maupun **USB OTG** menggunakan protokol **ESC/POS**, tanpa menyimpan file foto ke galeri atau penyimpanan internal perangkat.

## Fitur Utama

- **Kamera Instan (CameraX)**: Viewfinder real-time dengan dukungan *tap-to-focus*, ganti kamera depan/belakang, kontrol Flash (`Off` / `Auto` / `On`), serta rasio frame `3:4` dan `1:1`.
- **Zero-Storage Footprint**: Seluruh tangkapan gambar diproses secara *in-memory* (RAM) dan langsung dibersihkan (`bitmap.recycle()`) saat *Retake* atau *Done*—tanpa akses galeri dan tanpa izin penyimpanan (`WRITE_EXTERNAL_STORAGE` / `READ_MEDIA_IMAGES`).
- **Simulasi Kertas Struk & Dithering**: Pratinjau kertas termal lengkap dengan tepi bergerigi, konversi luminansi grayscale, serta pilihan **Floyd-Steinberg Dithering** (untuk foto) dan **Threshold** (untuk teks/dokumen).
- **Penyesuaian Sebelum Cetak**: Pengaturan *brightness*, *contrast*, stempel tanggal/waktu otomatis, serta catatan teks 1 baris di bagian bawah foto.
- **Dukungan ESC/POS Universal (58mm & 80mm)**:
  - **58mm**: area cetak efektif 48mm (`384 dots` @ 203 DPI).
  - **80mm**: area cetak efektif 72mm (`576 dots` @ 203 DPI).
  - Mengirim perintah raster bit image (`GS v 0`) secara *banded* untuk mencegah *buffer overflow*.
- **Koneksi & Kalibrasi Printer**:
  - Mendukung **Bluetooth Classic (SPP)** dan **USB OTG**.
  - Pengaturan tingkat kepekatan (*Light / Medium / Dark*), *feed lines* (`0–5` baris), *Auto-Cut* (khusus 80mm), serta fitur **Test Print**.

## Tech Stack

- **Bahasa**: Kotlin
- **UI**: Jetpack Compose + Material Design 3
- **Kamera**: Jetpack CameraX (`camera-core`, `camera-camera2`, `camera-lifecycle`, `camera-view`)
- **Penyimpanan Preferensi**: Jetpack DataStore (Preferences)
- **Komunikasi Printer**: Android `BluetoothSocket` (SPP) & `UsbManager`
- **Arsitektur**: MVVM (`ViewModel` + `StateFlow`)

## Izin Aplikasi

- `CAMERA` — untuk viewfinder dan pengambilan foto instan di RAM.
- `BLUETOOTH_SCAN` & `BLUETOOTH_CONNECT` (Android 12+) / `ACCESS_FINE_LOCATION` (Android 11 ke bawah) — untuk memindai dan terhubung ke printer termal Bluetooth.
- USB Host (`android.hardware.usb.host`) — untuk koneksi printer termal via kabel USB OTG.

## Cara Build

1. Clone repository ini lalu buka di **Android Studio**.
2. Jalankan di perangkat fisik (untuk pengujian kamera dan printer Bluetooth/USB):
   ```bash
   ./gradlew assembleDebug
