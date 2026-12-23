# DMan SYD (Versi 1)

Aplikasi Android Download Manager native (Kotlin + Jetpack Compose) dengan fokus stabilitas unduhan file besar dan dukungan **Multi-Part Resume**.

## Cara Build APK di GitHub Actions (Tanpa Komputer)

1. Upload seluruh isi folder ini ke repository GitHub Anda.
2. Buka tab **Actions** -> pilih **1. Generate Keystore (Jalankan Sekali)** -> klik **Run workflow**.
3. Setelah selesai, unduh artifact `DMan-SYD-Keystore-RAHASIA`.
4. Buka **Settings** -> **Secrets and variables** -> **Actions** -> **New repository secret**, lalu masukkan 4 secret sesuai `PANDUAN_SECRETS.txt`:
   - `KEYSTORE_BASE64`
   - `KEYSTORE_PASSWORD`
   - `KEY_ALIAS`
   - `KEY_PASSWORD`
5. Simpan file `dman-syd.jks` di tempat aman (misal Google Drive), lalu hapus artifact Keystore dari GitHub Actions.
6. Kembali ke tab **Actions** -> pilih **2. Build Release APK (DMan SYD)** -> klik **Run workflow**.
7. Unduh file `DMan-SYD-v1.0.x.apk` dari bagian Artifacts dan instal di HP Anda.

# DMan SYD (Versi 2)

Aplikasi Android Download Manager native (Kotlin + Jetpack Compose) dengan dukungan **Multi-Part Resume**, kategori file otomatis, *speed limiter*, *scheduler*, *batch download*, dan *backup/restore*.

## Fitur Tahap 2
- **Kategori File Otomatis**: Semua, Program/APK, Video, Musik, Dokumen, Arsip/ZIP, Foto, Lainnya.
- **Pencarian & Sortir**: Cari nama file secara instan dan urutkan berdasarkan Terbaru, Nama, atau Ukuran.
- **Batch Download**: Masukkan banyak URL sekaligus (satu URL per baris).
- **Speed Limiter**: Batasi kecepatan unduh (KB/s) agar jaringan tetap lancar.
- **Wi-Fi Only & Batas Baterai**: Jeda otomatis jika tidak terhubung Wi-Fi atau baterai di bawah ambang batas.
- **Scheduler**: Jadwalkan jam mulai dan jam berhenti unduhan otomatis setiap hari.
- **Backup & Restore**: Ekspor dan impor daftar unduhan dalam format JSON.
- **GitHub Releases Build**: Hasil APK diunggah ke menu **Releases** (gratis, tidak memakan kuota Actions Storage).
