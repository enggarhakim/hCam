# hcam

Perekam video ringan untuk Android 10 ke atas. Rekaman tetap berjalan saat layar terkunci atau aplikasi lain dibuka, dengan notifikasi yang selalu tampil. hcam tidak memakai izin internet dan tidak memerlukan pustaka pihak ketiga.

**[Unduh APK terbaru](https://github.com/enggarhakim/hCam/releases/latest/download/hcam.apk)** · [Semua versi](https://github.com/enggarhakim/hCam/releases) · [Lisensi MIT](LICENSE)

> Rekam hanya dengan sepengetahuan dan persetujuan orang yang direkam.

## Fitur

- Kamera depan atau belakang, 720p atau Full HD, dengan atau tanpa suara.
- Satu berkas per sesi, tanpa batas durasi. Rekaman tidak hilang saat baterai habis atau aplikasi dihentikan paksa.
- Kontrol berhenti di aplikasi dan di notifikasi.
- Folder penyimpanan dapat dipilih di memori internal. Bawaannya `Movies/hCam`.
- Perkiraan sisa kapasitas rekam dan tombol untuk memutar klip terakhir.

## Memasang

1. Unduh [hcam.apk](https://github.com/enggarhakim/hCam/releases/latest/download/hcam.apk), lalu buka di ponsel.
2. Izinkan pemasangan dari sumber tersebut jika Android memintanya.
3. Sejak 1.0.1 hcam memakai ID baru, jadi terpasang di samping hcam 1.0.0, hcam rc5, TimeCam atau FieldCam. Buka aplikasi lama sekali agar rekaman yang terputus dipulihkan, lalu hapus setelah hcam baru berjalan baik. Video lama tetap ada.
4. Jika pembaruan berikutnya ditolak karena konflik tanda tangan, hapus hcam lalu pasang lagi. Video tidak ikut terhapus.

## Merekam

1. Pilih kamera, resolusi dan suara. Aplikasi tidak menampilkan pratinjau, jadi uji posisi dengan klip pendek.
2. Tekan **Mulai merekam**. Berikan izin yang diminta, lalu tekan sekali lagi.
3. Tunggu status **Merekam** sebelum mengunci layar.
4. Tekan **Berhenti** di aplikasi atau notifikasi. Tunggu sampai penyimpanan selesai sebelum membuka atau menyalin video.

## Tetap merekam di latar belakang

- Saat pertama kali merekam, hcam meminta izin baterai tanpa batas. Pilih **Izinkan**. Izin ini juga ada di tombol **Baterai**.
- iQOO, vivo, OPPO dan beberapa merek lain punya pembatas tambahan. Buka **Izin aplikasi** → Baterai, lalu izinkan aktivitas latar belakang dan mulai otomatis. Jangan geser hcam dari daftar aplikasi terbaru.
- Android hanya memberi kamera kepada satu aplikasi. Jika aplikasi kamera lain dibuka, hcam menunggu dan melanjutkan rekaman di berkas yang sama setelah kamera bebas. Suara tetap direkam selama sistem mengizinkan.

## Jika baterai habis atau aplikasi dihentikan paksa

Video disimpan ke memori setiap sekitar 2 detik, jadi yang hilang hanya beberapa detik terakhir. Berkasnya langsung dapat diputar di banyak pemutar. Buka hcam sekali untuk melengkapi indeksnya, agar durasi dan geser waktu berfungsi di semua pemutar.

| Kualitas | Ruang per jam |
| --- | --- |
| 720p | 1,8 GB |
| 1080p | 3,6 GB |

Rekaman berhenti sendiri dan tersimpan jika:

- ruang tersisa 200 MB atau kurang;
- suhu ponsel kritis;
- notifikasi hcam dinonaktifkan.

## Penyimpanan dan privasi

- Video disimpan sebagai MP4 tanpa enkripsi di memori internal. Kartu SD tidak didukung.
- Aplikasi galeri atau cadangan awan di ponsel dapat mengunggah video secara otomatis.
- Mengganti folder hanya berlaku untuk video baru. Video lama tidak dipindahkan atau dihapus.

## Perubahan 1.0.1

- ID paket menjadi `id.nggr.hcam`. Cara merekam tidak berubah.

## Perubahan 1.0.0

- Rekaman tidak lagi hilang saat baterai habis, aplikasi dihentikan paksa atau ponsel mati mendadak.
- Tidak ada lagi pergantian berkas. Satu sesi menjadi satu video.
- Rekaman berlanjut setelah aplikasi kamera lain ditutup.
- Permintaan izin baterai tanpa batas langsung dari aplikasi.
- Tampilan lebih ringkas, tetap tanpa pratinjau kamera.
- ID paket menjadi `id.enggar.hcam` dan folder bawaan menjadi `Movies/hCam`.

Riwayat versi lain ada di [Releases](https://github.com/enggarhakim/hCam/releases).

## Status pengujian

- **Android 14 (emulator):** sudah diuji merekam lebih dari 6 menit dengan pindah aplikasi, layar mati dan mode hemat daya, membuka aplikasi kamera lain, mematikan paksa aplikasi, dan memutus daya. Rekaman tetap tersedia di semua skenario.
- **Android 10:** aplikasi dapat dipasang dan dibuka, tetapi perekaman belum diuji.
- **Ponsel fisik:** belum diuji. Pembatas baterai buatan vivo dan OPPO tidak ada di emulator. Uji rekaman 30 menit dengan layar terkunci sebelum mengandalkan aplikasi ini.

## Membangun dari kode sumber

Kebutuhan: JDK 17, Gradle 8.9 dan Android SDK 35 dengan `ANDROID_HOME` yang sudah diatur. `mp4-test.sh` memerlukan ffmpeg.

```sh
javac -d build/check app/src/main/java/id/enggar/hcam/Policy.java PolicyTest.java
java -cp build/check id.enggar.hcam.PolicyTest
sh mp4-test.sh
gradle :app:assembleRelease
```

APK tersedia di `app/build/outputs/apk/release/app-release.apk`. Saat merilis, unggah berkas ini ke halaman rilis dengan nama `hcam.apk`.

Agar setiap versi dapat dipasang sebagai pembaruan, pakai satu kunci tanda tangan tetap melalui variabel lingkungan `HCAM_KEYSTORE` (lokasi berkas kunci), `HCAM_STORE_PASSWORD`, `HCAM_KEY_ALIAS` dan `HCAM_KEY_PASSWORD`. Tanpa variabel ini, build memakai kunci debug di komputer tersebut. Jangan menyimpan kunci di repositori.

## Referensi

Implementasi mandiri dengan referensi konsep [Hidden-Cam](https://github.com/Xphinx-X/Hidden-Cam) dan [HiddenCam](https://github.com/ofand04/HiddenCam).

## Lisensi

[MIT](LICENSE) © 2026 Enggar Hakim. Bebas dipakai, diubah dan disebarkan asal pemberitahuan hak cipta tetap disertakan.
