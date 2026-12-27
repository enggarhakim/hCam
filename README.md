# TimeCam • Android 10+

Body camera ringan untuk perekaman dengan persetujuan. Java, Camera2, MediaRecorder, tanpa izin internet dan tanpa dependensi aplikasi pihak ketiga.

**[Unduh APK dari Releases](https://github.com/enggarhakim/FieldCam/releases)** · Pilih versi 1.0.0-rc4 untuk pengujian. APK dan ZIP 0.1.0 di direktori utama merupakan arsip versi pertama. Seluruh APK menggunakan sertifikat uji yang sama. Validasi fisik iQOO dan OPPO masih diperlukan.

## TimeCam 1.0.0-rc4

FieldCam kini bernama TimeCam. Ikon kamera dengan jarum jam, nama di layar utama dan judul notifikasi diperbarui. Nama berkas baru diawali `TimeCam_`. Paket `id.enggar.fieldcam`, folder bawaan `Movies/FieldCam` dan pilihan folder sebelumnya dipertahankan. Video lama tidak dipindahkan. Mekanisme perekaman tetap sama dengan RC3.

## Mulai merekam

1. Pilih kamera melalui sakelar **Kamera belakang** (mati) atau **Kamera depan** (aktif). Arahkan lensa yang dipilih ke objek. Pastikan orang yang direkam tahu dan setuju. Uji posisi dengan klip pendek karena aplikasi tidak menampilkan pratinjau.
2. Pilih 720p atau Full HD dan suara jika perlu. Izinkan kamera, notifikasi serta mikrofon bila digunakan. Tekan **Mulai merekam** lagi setelah memberikan izin.
3. Tunggu **Merekam** dan periksa notifikasi. Sesi dimulai dari aplikasi yang terlihat dan menggunakan foreground service agar dapat berlanjut saat layar terkunci atau aplikasi lain dibuka. Tidak ada mulai otomatis.
4. Tekan **Berhenti** di aplikasi atau notifikasi. Pilih **Putar klip terakhir** atau buka folder yang dipilih. MP4 tidak terenkripsi. Pemutar yang dipilih mendapat izin baca sementara. Sinkronisasi galeri ponsel bisa mengunggah video.

## Kontinuitas perekaman RC3

- Jika penyiapan file berikutnya gagal, aplikasi mencoba lagi setelah 400 dan 1.200 milidetik selama klip yang sama masih aktif. Gangguan saat menampilkan klip di galeri juga dicoba ulang tanpa memutus rekaman.
- Jika perekam mencapai batas ukuran, FieldCam mencoba membuat klip baru dengan kamera yang masih terbuka setelah memeriksa metadata klip sebelumnya. Jalur cadangan ini dapat menimbulkan jeda. Tombol Berhenti membatalkan kelanjutan sesi.
- Untuk pengujian panjang, mulai dengan 720p, folder bawaan dan ruang kosong minimal 3 GB per jam. Periksa durasi dan batas antarklip dengan merekam stopwatch selama satu jam. Ulangi dengan layar terkunci dan aplikasi nonkamera. Jangan mengandalkan aplikasi untuk peristiwa penting sebelum uji perangkat.
- Penghentian paksa, baterai habis, pencabutan izin, kamera yang diambil aplikasi lain, gangguan perangkat atau penyimpanan penuh tetap dapat menghentikan sesi. Tidak ada upaya memulai ulang setelah pengguna atau sistem menghentikan layanan.

## Kamera dan penyimpanan di 1.0.0-rc3

- Pilih kamera dan folder sebelum merekam. Keduanya dikunci selama sesi dan diingat ketika aplikasi dibuka kembali. Kamera tidak beralih otomatis apabila lensa pilihan gagal dibuka.
- Ketuk **Pilih folder video** → **Pilih subfolder di memori internal**. Pilih atau buat subfolder, lalu setujui akses baca dan tulis menggunakan pemilih folder Android. Hanya subfolder internal yang didukung. Jika RC2 menggunakan kartu SD, RC3 mengembalikan tujuan ke Movies/FieldCam saat aplikasi dibuka.
- Gunakan **Kembali ke Movies/FieldCam** untuk memulihkan lokasi bawaan. Perubahan berlaku bagi video baru. File lama tidak dipindahkan. Akses ke folder khusus sebelumnya dilepas saat berganti lokasi.
- Ruang internal diperiksa sebelum dan selama sesi. Klip dapat terlihat sebelum penulisan selesai. Tunggu sesi berhenti sebelum membuka atau menyalin klip aktif. Jika izin dicabut, pilih ulang folder. Aplikasi tidak mengalihkan rekaman ke lokasi lain.
- Uji kedua kamera dalam posisi tegak dan mendatar. Pastikan klip tersimpan di lokasi pilihan setelah aplikasi dibuka ulang dan setelah pergantian klip. Coba batalkan pemilihan folder dan pastikan tujuan tidak berubah. Uji juga pencabutan izin sebelum memulai sesi.

## Perubahan 1.0.0-rc1

- Pergantian berkas memakai setNextOutputFile tanpa membuka ulang kamera. Target 150 MB di 720p, 300 MB di 1080p dan 75 MB di 480p cadangan. Durasi sekitar lima menit bergantung pada bitrate dan perangkat. Jeda tetap mungkin terjadi.
- H.264 dengan target 30 fps, suara AAC opsional. Resolusi mengikuti dukungan kamera. Orientasi dikunci saat sesi mulai. Estimasi kapasitas berdasarkan ruang kosong dan bitrate target, tanpa memperhitungkan overhead MP4 dan daya baterai.
- Penghentian saat ruang tersisa 200 MB atau kurang, status termal kritis, notifikasi dinonaktifkan atau kamera terputus. Perilaku saat batas klip tercapai diperbarui di RC3. Tidak menghapus klip lama.
- Pemeriksaan metadata video saat berhenti, pemberitahuan gangguan dan akses ke klip terakhir. Klip yang sedang ditulis tetap dapat hilang saat proses dihentikan paksa. Tidak ada jaminan pemulihan.
- Menu **Izin & baterai aplikasi** membuka info aplikasi. Pengaturan daya, interupsi kamera dan kebijakan sistem berbeda antarperangkat. Aplikasi tidak dapat menjamin sesi tanpa interupsi.

## Pengujian

Jalankan dari direktori proyek dengan JDK 17. Uji ini mencakup 53 pemeriksaan aturan penyimpanan, suhu, notifikasi, orientasi dan perkiraan kapasitas.

```sh
javac -d build/check app/src/main/java/id/enggar/fieldcam/Policy.java PolicyTest.java
java -cp build/check id.enggar.fieldcam.PolicyTest
```

Untuk setiap ponsel, catat model, versi OS, pengaturan daya, baterai awal dan akhir serta durasi setiap klip. Gunakan jam atau stopwatch sebagai objek uji.

| Skenario | Kriteria pemeriksaan |
| --- | --- |
| 720p tanpa audio, layar terkunci 15 menit lalu aplikasi nonkamera 15 menit | Rekaman berlanjut, semua klip dapat diputar, catat selisih waktu antarberkas |
| 1080p dengan audio selama 30 menit | Periksa resolusi aktual, sinkronisasi audio, orientasi dan suhu |
| Hentikan saat pergantian klip | Periksa klip terakhir, kamera bebas dan sesi baru dapat dimulai |
| Tolak izin, nonaktifkan notifikasi atau buka aplikasi kamera lain | Pastikan status sesuai, periksa penghentian dan klip yang sudah selesai |
| Perbarui dari 0.1.0 | Aplikasi dapat diperbarui dan klip lama tetap tersedia |

## Build

JDK 17, Gradle 8.9, Android SDK 35. Atur ANDROID_HOME dan jalankan `gradle :app:assembleDebug`. APK ada di app/build/outputs/apk/debug/. Wrapper tidak disertakan. Untuk distribusi produksi gunakan kunci jangka panjang yang dikelola pemilik proyek di luar repositori. Pergantian sertifikat dapat memerlukan instalasi ulang.

Implementasi mandiri dengan referensi konsep [Hidden-Cam](https://github.com/Xphinx-X/Hidden-Cam) dan [HiddenCam](https://github.com/ofand04/HiddenCam).
