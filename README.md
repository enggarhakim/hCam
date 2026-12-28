# hcam

Perekam video ringan untuk Android 10 ke atas. Rekaman tetap berjalan saat layar terkunci atau aplikasi lain dibuka, dengan notifikasi yang selalu tampil. hcam tidak memakai izin internet dan tidak memerlukan pustaka pihak ketiga.

**[Unduh APK dari Releases](https://github.com/enggarhakim/FieldCam/releases)** · Versi terbaru: 1.0.0-rc5 (pra-rilis)

> Rekam hanya dengan sepengetahuan dan persetujuan orang yang direkam.

## Fitur

- Kamera depan atau belakang, 720p atau Full HD, dengan atau tanpa suara.
- Satu berkas panjang per sesi, hingga 3,8 GB.
- Kontrol berhenti di aplikasi dan di notifikasi.
- Folder penyimpanan dapat dipilih di memori internal. Bawaannya `Movies/FieldCam`.
- Perkiraan sisa kapasitas rekam dan tombol untuk memutar klip terakhir.

## Memasang

1. Unduh berkas `hcam-….apk` dari halaman Releases, lalu buka di ponsel.
2. Izinkan pemasangan dari sumber tersebut jika Android memintanya.
3. Jika muncul pesan aplikasi tidak terpasang karena konflik, versi lama (FieldCam atau TimeCam) ditandatangani dengan kunci lain. Salin dahulu video penting, hapus versi lama, lalu pasang lagi.

## Merekam

1. Pilih kamera, resolusi dan suara. Aplikasi tidak menampilkan pratinjau, jadi uji posisi dengan klip pendek.
2. Tekan **Mulai merekam**. Berikan izin yang diminta, lalu tekan sekali lagi.
3. Tunggu status **Merekam** sebelum mengunci layar.
4. Tekan **Berhenti** di aplikasi atau notifikasi. Tunggu sampai penyimpanan selesai sebelum membuka atau menyalin video.

Agar sistem tidak menutup aplikasi, buka **Izin & baterai aplikasi** dan pilih baterai **Tanpa batas**. Nama menu berbeda di tiap merek. Langkah ini penting di iQOO dan OPPO.

## Durasi rekaman

Sampai rc4, berkas diganti setiap sekitar 5 menit. Mulai rc5 berkas baru diganti saat mendekati 3,8 GB, karena format MP4 yang dipakai dibatasi 4 GB.

| Kualitas | Perkiraan durasi per berkas | Ruang per jam |
| --- | --- | --- |
| 720p | 2 jam | 1,8 GB |
| 1080p | 1 jam | 3,6 GB |

Setelah batas tercapai, perekaman dilanjutkan ke berkas berikutnya. Jeda singkat mungkin terjadi, bergantung pada perangkat.

**Risiko berkas panjang:** MP4 baru dapat diputar setelah rekaman ditutup dengan benar. Jika baterai habis atau aplikasi dihentikan paksa, seluruh berkas yang sedang direkam dapat hilang. Untuk peristiwa penting, hentikan dan mulai ulang secara berkala.

Rekaman berhenti sendiri jika:

- ruang tersisa 200 MB atau kurang;
- suhu ponsel kritis;
- notifikasi hcam dinonaktifkan;
- kamera diambil aplikasi lain atau izinnya dicabut.

## Penyimpanan dan privasi

- Video disimpan sebagai MP4 tanpa enkripsi di memori internal. Kartu SD tidak didukung.
- Aplikasi galeri atau cadangan awan di ponsel dapat mengunggah video secara otomatis.
- Mengganti folder hanya berlaku untuk video baru. Video lama tidak dipindahkan atau dihapus.

## Perubahan 1.0.0-rc5

- Nama menjadi hcam, dengan ikon lingkaran hitam dan titik merah. Berkas baru diawali `hcam_`.
- Batas 5 menit per berkas dihapus.
- CPU dijaga tetap aktif selama merekam saat layar mati.
- Sesi tidak lagi dihentikan hanya karena pemeriksaan satu klip gagal.
- Layar utama hanya menampilkan nomor versi.
- APK dibangun otomatis oleh GitHub Actions.

ID paket `id.enggar.fieldcam` dan folder bawaan tidak berubah. Riwayat versi lain ada di [Releases](https://github.com/enggarhakim/FieldCam/releases).

## Status pengujian

Aturan penyimpanan, suhu, orientasi dan kelanjutan sesi diperiksa otomatis. Perekaman panjang **belum diuji di ponsel fisik**. Sebelum mengandalkannya, uji:

| Skenario | Yang diperiksa |
| --- | --- |
| 720p selama 30 menit, layar terkunci | Satu berkas utuh yang dapat diputar sampai akhir |
| 1080p dengan suara selama 30 menit | Sinkronisasi suara, orientasi dan suhu |
| 1080p lebih dari 70 menit | Rekaman berlanjut ke berkas kedua, catat jedanya |
| Buka aplikasi kamera lain saat merekam | Klip yang sudah direkam tersimpan |

## Membangun dari kode sumber

Kebutuhan: JDK 17, Gradle 8.9 dan Android SDK 35 dengan `ANDROID_HOME` yang sudah diatur.

```sh
javac -d build/check app/src/main/java/id/enggar/fieldcam/Policy.java PolicyTest.java
java -cp build/check id.enggar.fieldcam.PolicyTest
gradle :app:assembleDebug
```

APK tersedia di `app/build/outputs/apk/debug/`. Tag `v*` membuat GitHub Actions membangun APK dan melampirkannya ke rilis.

Agar setiap versi dapat dipasang sebagai pembaruan, simpan kunci tanda tangan tetap di **Settings → Secrets and variables → Actions**: `HCAM_KEYSTORE_BASE64`, `HCAM_STORE_PASSWORD`, `HCAM_KEY_ALIAS` dan `HCAM_KEY_PASSWORD`. Tanpa secret ini, setiap build memakai kunci debug sementara yang berbeda. Jangan menyimpan kunci di repositori.

## Referensi

Implementasi mandiri dengan referensi konsep [Hidden-Cam](https://github.com/Xphinx-X/Hidden-Cam) dan [HiddenCam](https://github.com/ofand04/HiddenCam).
