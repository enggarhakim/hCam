# FieldCam 0.1.0

Prototipe body camera Android 10+ berbasis Java, Camera2 dan MediaRecorder. Tanpa pustaka runtime tambahan dan tanpa izin internet. Implementasi mandiri. Referensi konsep [Hidden-Cam](https://github.com/Xphinx-X/Hidden-Cam) dan [HiddenCam](https://github.com/ofand04/HiddenCam).

## Penggunaan

1. Pasang ponsel dengan kamera belakang menghadap objek. Beri tahu orang yang direkam dan pastikan mereka setuju. Tidak ada pratinjau. Uji posisi dengan klip singkat.
2. Jika perlu, buka Pengaturan baterai aplikasi lalu pilih izin aktivitas latar belakang bila tersedia. Opsi bergantung pada firmware.
3. Pilih 720p atau Full HD dan aktifkan suara jika perlu. Izinkan kamera, notifikasi serta mikrofon jika digunakan. Tekan Mulai merekam lagi setelah izin diberikan.
4. Tunggu tulisan Merekam. Sesi memakai foreground service sehingga dapat berlanjut saat membuka aplikasi lain atau mengunci layar. Tekan Berhenti melalui notifikasi atau aplikasi.
5. Periksa Movies/FieldCam di galeri. File MP4 tidak dienkripsi. Sinkronisasi galeri perangkat dapat menyalin klip ke cloud.

## Batasan dan uji perangkat

- Target H.264 30 fps, 4 atau 8 Mbps, sekitar 1,8 atau 3,6 GB/jam sebelum audio dan overhead. Resolusi turun bila tidak tersedia. Orientasi mengikuti awal sesi.
- Klip ditutup tiap sekitar 5 menit dan sesi kamera dikonfigurasi ulang sehingga ada potensi jeda. Klip aktif bisa hilang jika proses dimatikan. Rekaman berhenti ketika ruang hampir habis. Tidak ada penghapusan klip lama otomatis.
- Android dapat menghentikan layanan, misalnya saat kamera diambil aplikasi lain. Tidak ada mulai otomatis setelah penghentian. Uji sebelum pemakaian penting.
- Uji iQOO dan OPPO secara terpisah. Catat model dan versi OS. Mulai 720p tanpa audio, kunci 6 menit lalu buka aplikasi nonkamera 6 menit. Hentikan lewat notifikasi. Putar ketiga klip, cek durasi, jeda, orientasi dan tidak adanya suara. Ulangi dalam Full HD dengan suara dan periksa sinkronisasi. Uji penolakan izin serta interupsi kamera. Belum ada hasil uji fisik.

## Build

Gunakan JDK 17, Gradle 8.9 dan Android SDK 35. Atur ANDROID_HOME. Jalankan gradle :app:assembleDebug dari direktori proyek. APK ada di app/build/outputs/apk/debug/. Wrapper tidak disertakan. APK uji menggunakan sertifikat sementara. Untuk publikasi gunakan kunci rilis sendiri yang disimpan di luar repositori. APK dengan tanda tangan berbeda perlu instalasi ulang.
