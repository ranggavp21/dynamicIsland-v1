# Dynamic Island untuk Android

Kapsul ala Dynamic Island di bagian atas layar (overlay).

## Fitur
1. **Dynamic Notification** – notifikasi masuk tampil sebagai kapsul 5 detik.
2. **Notifikasi panggilan** – nama kontak, status, tombol Tolak/Jawab.
3. **Music Player** – judul, artis, animasi bar, play/pause/next/prev (semua aplikasi musik via MediaSession).
4. **Informasi baterai** – kapsul muncul saat charger dicolok/dicabut dan saat baterai ≤ 20%.
5. **Expand** – ketuk kapsul untuk tampilan lengkap. Saat idle, ketuk titik kecil untuk melihat 5 notifikasi terbaru.
6. **Sistem penangkap semua notifikasi** – `IslandListener` (NotificationListenerService) mencatat semua notifikasi masuk (daftar juga tampil di layar utama aplikasi).

## Build
Push ke GitHub → tab **Actions** → workflow *Build APK* → unduh artifact `DynamicIsland-debug-apk`.
Atau buka folder di Android Studio lalu Run.

## Setup di HP
1. Install APK, buka aplikasi.
2. Tombol 1: izin "tampil di atas aplikasi lain".
3. Tombol 2: aktifkan akses notifikasi untuk aplikasi ini.
   (Android 13+ untuk APK di luar Play Store: Info Aplikasi → ⋮ → *Izinkan setelan terbatas* dulu.)
4. Tombol 3: aktifkan Dynamic Island. Gunakan tombol Demo untuk uji tampilan.

## Catatan
- Tombol Jawab/Tolak memakai aksi dari notifikasi aplikasi telepon bawaan; nama tombolnya dideteksi (Answer/Jawab/Decline/Tolak, dll).
- Riwayat notifikasi disimpan di memori (hilang saat proses dimatikan).
