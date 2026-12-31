<p align="center"><img src="docs/ikon.svg" width="96" alt="Ikon zxcvasdf"></p>

<h1 align="center">zxcvasdf</h1>

<p align="center"><b>Tekan rekam, kunci layarnya, dan zxcvasdf akan tetap merekam.</b></p>

<p align="center">
<a href="https://github.com/enggarhakim/hCam/releases/latest/download/hcam.apk"><b>⬇ Unduh APK terbaru</b></a> ·
<a href="https://github.com/enggarhakim/hCam/releases">Semua versi</a> ·
<a href="LICENSE">Lisensi MIT</a>
</p>

zxcvasdf adalah perekam video untuk Android 10 ke atas. Ukurannya hanya sekitar 50 KB, gratis, dan tidak meminta izin internet, jadi aplikasi ini tidak bisa mengirim video Anda ke mana pun.

> Rekamlah hanya jika orang yang direkam tahu dan setuju.

## Apa yang bisa dilakukan?

**Merekam saat layar mati.** Anda juga bisa membuka aplikasi lain sambil merekam. Notifikasinya selalu tampil, sehingga Anda tahu kapan zxcvasdf sedang bekerja.

**Menjaga video saat baterai habis.** Rekaman disimpan setiap sekitar 2 detik. Kalau ponsel tiba-tiba mati atau aplikasinya dihentikan paksa, yang hilang hanya beberapa detik terakhir.

**Merekam tanpa batas durasi.** Satu sesi menjadi satu video utuh, selama ruang penyimpanannya masih cukup. Perkiraan sisa waktunya tampil di layar utama.

**Mengikuti pilihan Anda.** Pakai kamera depan atau belakang, 720p atau Full HD, dengan atau tanpa suara. Folder penyimpanannya pun bisa diganti.

**Nama dan ikon sendiri.** Tombol **Ganti nama** mengubah nama di aplikasi, notifikasi, dan pintasan layar utama. Tombol **Ganti ikon** menyediakan ikon original dan kartu. Daftar aplikasi dan Setelan tetap menampilkan nama zxcvasdf, karena Android tidak mengizinkan nama itu diubah setelah aplikasi dipasang.

## Cara memasang

1. Buka [tautan ini](https://github.com/enggarhakim/hCam/releases/latest/download/hcam.apk) dari ponsel untuk mengunduh `hcam.apk`, lalu ketuk berkasnya.
2. Android mungkin bertanya apakah Anda mengizinkan pemasangan dari sumber tersebut. Pilih izinkan.

Pernah memakai hcam 1.0.1? Aplikasinya sama, hanya namanya yang baru. Hapus hcam dulu, lalu pasang zxcvasdf. Video Anda tidak ikut terhapus.

Pernah memakai hcam 1.0.0, TimeCam, atau FieldCam? Versi baru ini akan terpasang sebagai aplikasi terpisah. Buka aplikasi lama sekali supaya rekaman yang sempat terputus dipulihkan, lalu hapus setelah zxcvasdf berjalan baik. Video lama Anda tetap ada.

## Cara merekam

1. Pilih kamera, kualitas gambar, dan suara.
2. Tekan **Mulai merekam**. Pada pemakaian pertama, berikan izin yang diminta, lalu tekan sekali lagi.
3. Tunggu sampai muncul tulisan **Merekam**. Setelah itu layar boleh dikunci.
4. Kalau sudah selesai, tekan **Berhenti** di aplikasi atau di notifikasi. Tunggu sampai penyimpanannya selesai sebelum membuka atau menyalin video.

zxcvasdf tidak menampilkan gambar kamera di layar. Karena itu, buat dulu satu klip pendek untuk memeriksa arah kameranya, lalu lihat hasilnya lewat tombol **Putar terakhir**. Video tersimpan di `Movies/hCam`, kecuali Anda memilih folder lain. Folder baru hanya berlaku untuk rekaman berikutnya, jadi video lama tidak ikut berpindah.

## Supaya rekaman tidak berhenti di tengah jalan

Saat pertama kali merekam, zxcvasdf akan meminta izin baterai tanpa batas. Pilih **Izinkan**. Kalau terlewat, izinnya masih bisa dibuka lewat tombol **Baterai**.

Ponsel iQOO, vivo, OPPO, dan beberapa merek lain punya penghemat baterai tambahan yang bisa mematikan aplikasi. Buka **Izin aplikasi**, masuk ke Baterai, lalu izinkan aktivitas latar belakang dan mulai otomatis. Jangan geser zxcvasdf dari daftar aplikasi terbaru selama merekam.

zxcvasdf juga akan berhenti sendiri dan menyimpan videonya jika ruang tersisa 200 MB, suhu ponsel sudah kritis, atau notifikasinya dimatikan.

## Yang sering ditanyakan

**Berapa ruang yang dibutuhkan?**
Sekitar 1,8 GB per jam untuk 720p dan 3,6 GB per jam untuk Full HD.

**Bagaimana kalau saya membuka aplikasi kamera lain?**
Android hanya memberikan kamera kepada satu aplikasi, jadi gambar di zxcvasdf akan terjeda. Setelah kameranya bebas, rekaman berlanjut di video yang sama. Suaranya tetap direkam selama Android mengizinkan.

**Baterai habis saat merekam. Apa yang harus saya lakukan?**
Videonya biasanya sudah bisa langsung diputar. Meski begitu, buka zxcvasdf sekali setelah ponsel menyala, karena aplikasi akan merapikan video yang terputus supaya durasinya benar dan bisa digeser di semua pemutar.

**Apakah video saya aman?**
zxcvasdf menyimpan video di memori internal ponsel sebagai MP4 biasa tanpa enkripsi, dan kartu SD belum didukung. Siapa pun yang bisa membuka ponsel Anda dapat memutarnya. Aplikasi galeri atau pencadangan awan juga mungkin mengunggahnya secara otomatis, jadi periksa pengaturannya.

**Kenapa pembaruan ditolak karena konflik tanda tangan?**
APK saat ini memakai kunci tanda tangan sementara. Hapus zxcvasdf, lalu pasang versi barunya. Video Anda tidak ikut terhapus.

## Sudah diuji di mana?

hcam 1.0.1 lulus uji di emulator Android 10 dan 14. Pengujiannya mencakup rekaman lebih dari 6 menit dengan layar mati dan mode hemat daya, membuka aplikasi kamera lain, menghentikan aplikasi secara paksa, sampai memutus daya. Rekamannya tetap ada di semua percobaan itu.

Versi 1.0.2 juga lulus rekaman 9 menit dengan kamera depan dan belakang di emulator Android 14 dan 16, termasuk saat kameranya direbut aplikasi lain atau drivernya mati. Kamera depan di ponsel fisik masih perlu diuji ulang.

**Di ponsel fisik, hcam 1.0.1 sudah berhasil diuji di OPPO dengan Android 17.** Rekaman 30 menit atau lebih dengan layar terkunci tersimpan utuh, bisa diputar sampai akhir, dan suaranya ikut terekam.

Ponsel merek lain belum diuji, dan pengaturan baterainya bisa berbeda. Sebelum dipakai untuk momen penting, coba dulu merekam 30 menit dengan layar terkunci di ponsel Anda. Kalau ada masalah, ceritakan di [Issues](https://github.com/enggarhakim/hCam/issues) beserta merek ponsel dan versi Androidnya.

<details>
<summary><b>Riwayat perubahan</b></summary>

### 1.0.2

- Nama aplikasi menjadi zxcvasdf. Folder bawaannya tetap `Movies/hCam`.
- Kamera yang berhenti mengirim gambar tanpa melaporkan galat kini dibuka ulang, dan rekaman berlanjut di video yang sama.
- Sakelar kualitas dan suara kini menyebutkan pilihan yang sedang aktif, seperti sakelar kamera.
- Nama dan ikon aplikasi bisa diganti dari layar utama.
- Layar utama menampilkan catatan sesi terakhir, termasuk kapan dan kenapa rekaman terputus.

### 1.0.1

- ID paket menjadi `id.nggr.hcam`. Cara merekamnya tidak berubah.

### 1.0.0

- Rekaman tidak lagi hilang saat baterai habis, aplikasi dihentikan paksa, atau ponsel mati mendadak.
- Satu sesi menjadi satu video, tanpa pergantian berkas.
- Rekaman berlanjut setelah aplikasi kamera lain ditutup.
- Izin baterai tanpa batas bisa diminta langsung dari aplikasi.
- Tampilannya lebih ringkas.
- ID paket menjadi `id.enggar.hcam` dan folder bawaannya menjadi `Movies/hCam`.

Versi sebelumnya ada di [Releases](https://github.com/enggarhakim/hCam/releases).

</details>

<details>
<summary><b>Untuk pengembang: membangun dari kode sumber</b></summary>

zxcvasdf ditulis dengan Java tanpa pustaka pihak ketiga. Untuk membangunnya, siapkan JDK 17, Gradle 8.9, dan Android SDK 35 dengan `ANDROID_HOME` yang sudah diatur. `mp4-test.sh` juga memerlukan ffmpeg.

```sh
javac -d build/check app/src/main/java/id/enggar/hcam/Policy.java PolicyTest.java
java -cp build/check id.enggar.hcam.PolicyTest
sh mp4-test.sh
gradle :app:assembleRelease
```

Hasilnya ada di `app/build/outputs/apk/release/app-release.apk`. Saat merilis, unggah berkas ini dengan nama `hcam.apk` supaya tautan unduh di atas tetap berfungsi.

Untuk memakai kunci tanda tangan sendiri, isi variabel lingkungan `HCAM_KEYSTORE` (lokasi berkas kunci), `HCAM_STORE_PASSWORD`, `HCAM_KEY_ALIAS`, dan `HCAM_KEY_PASSWORD`. Tanpa variabel ini, APK ditandatangani dengan kunci debug di komputer Anda. Jangan menyimpan kunci di repositori.

</details>

## Lisensi

zxcvasdf dibuat oleh Enggar Hakim dengan [lisensi MIT](LICENSE). Silakan dipakai, diubah, dan dibagikan, asalkan pemberitahuan hak ciptanya tetap disertakan. Konsepnya terinspirasi dari [Hidden-Cam](https://github.com/Xphinx-X/Hidden-Cam) dan [HiddenCam](https://github.com/ofand04/HiddenCam), sedangkan kodenya dibuat secara mandiri.
