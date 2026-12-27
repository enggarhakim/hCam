package id.enggar.fieldcam;

import android.app.*;
import android.content.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.*;

public class Main extends Activity {
  LinearLayout panel;
  TextView status, time, info;
  Button action, play;
  Switch sound, full;
  Handler clock = new Handler(Looper.getMainLooper());
  static final int WHITE = 0xffeff5fa, GREEN = 0xff61e9bc, GRAY = 0xffafc2cf;

  int dp(int a) {
    return Math.round(a * getResources().getDisplayMetrics().density);
  }

  <T extends TextView> T add(T v, String s, int size, int color, int margin) {
    v.setText(s);
    v.setTextSize(size);
    v.setTextColor(color);
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
    lp.topMargin = dp(margin);
    panel.addView(v, lp);
    return v;
  }

  void tint(Button b, int color) {
    GradientDrawable bg = new GradientDrawable();
    bg.setColor(color);
    bg.setCornerRadius(dp(15));
    b.setBackground(bg);
  }

  Button button(String label, View.OnClickListener listener) {
    Button b = add(new Button(this), label, 16, WHITE, 14);
    b.setAllCaps(false);
    b.setMinHeight(dp(54));
    tint(b, 0xff213748);
    b.setOnClickListener(listener);
    return b;
  }

  public void onCreate(Bundle state) {
    super.onCreate(state);
    Capture.channel(this);
    SharedPreferences prefs = getSharedPreferences(Capture.PREFS, 0);
    if (!Capture.active && prefs.getBoolean("inProgress", false)) {
      Capture.message = "Sesi terputus • Periksa galeri";
      prefs.edit().putBoolean("inProgress", false).apply();
    }
    String latest = prefs.getString("latest", null);
    if (latest != null && Capture.latest == null) Capture.latest = Uri.parse(latest);
    ScrollView page = new ScrollView(this);
    page.setBackgroundColor(0xff0c1924);
    panel = new LinearLayout(this);
    panel.setOrientation(LinearLayout.VERTICAL);
    page.addView(panel);
    setContentView(page);
    page.setOnApplyWindowInsetsListener(
        (v, i) -> {
          panel.setPadding(
              dp(24) + i.getSystemWindowInsetLeft(),
              dp(22) + i.getSystemWindowInsetTop(),
              dp(24) + i.getSystemWindowInsetRight(),
              dp(30) + i.getSystemWindowInsetBottom());
          return i;
        });
    add(new TextView(this), "FieldCam", 31, WHITE, 0);
    add(new TextView(this), "BODY CAMERA     /     LENSA BELAKANG", 12, GRAY, 6);
    status = add(new TextView(this), "", 16, GREEN, 30);
    time = add(new TextView(this), "00:00:00", 46, WHITE, 2);
    time.setTypeface(android.graphics.Typeface.MONOSPACE);
    info = add(new TextView(this), "", 14, GRAY, 6);
    full = add(new Switch(this), "Full HD 1080p", 17, WHITE, 24);
    sound = add(new Switch(this), "Rekam suara", 17, WHITE, 18);
    full.setChecked(prefs.getBoolean("hd", false));
    full.setOnCheckedChangeListener((v, on) -> prefs.edit().putBoolean("hd", on).apply());
    action =
        button(
            "Mulai merekam",
            v -> {
              if (Capture.active) startService(new Intent(this, Capture.class).setAction("STOP"));
              else begin();
            });
    action.setMinHeight(dp(66));
    add(
        new TextView(this),
        "Pastikan orang yang direkam mengetahui dan menyetujui perekaman. Tunggu status Merekam"
            + " sebelum mengunci layar.",
        15,
        GRAY,
        18);
    play =
        button(
            "Putar klip terakhir",
            v -> {
              Uri uri = Capture.latest;
              if (uri == null) return;
              try {
                startActivity(
                    new Intent(Intent.ACTION_VIEW)
                        .setDataAndType(uri, "video/mp4")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
              } catch (Exception e) {
                Toast.makeText(this, "Buka Movies/FieldCam melalui Galeri", Toast.LENGTH_LONG)
                    .show();
              }
            });
    button(
        "Izin & baterai aplikasi",
        v ->
            settings(
                new Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName()))));
    add(
        new TextView(this),
        "Pilih Baterai → Tanpa batas atau izinkan aktivitas latar belakang jika tersedia. Nama menu"
            + " bergantung pada perangkat.",
        14,
        GRAY,
        10);
    add(
        new TextView(this),
        "Galeri  /  Movies  /  FieldCam\nMP4 • Durasi klip bervariasi • Tanpa enkripsi",
        14,
        GRAY,
        20);
  }

  void settings(Intent intent) {
    try {
      startActivity(intent);
    } catch (Exception e) {
      Toast.makeText(this, "Buka Setelan → Aplikasi → FieldCam", Toast.LENGTH_LONG).show();
    }
  }

  void begin() {
    ArrayList<String> permissions = new ArrayList<>();
    permissions.add("android.permission.CAMERA");
    if (sound.isChecked()) permissions.add("android.permission.RECORD_AUDIO");
    if (Build.VERSION.SDK_INT >= 33) permissions.add("android.permission.POST_NOTIFICATIONS");
    permissions.removeIf(p -> checkSelfPermission(p) == 0);
    if (!permissions.isEmpty()) {
      requestPermissions(permissions.toArray(new String[0]), 3);
      return;
    }
    if (!Capture.visible(this)) {
      Toast.makeText(this, "Aktifkan notifikasi perekaman dahulu.", Toast.LENGTH_LONG).show();
      settings(
          new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
              .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
      return;
    }
    try {
      getSystemService(NotificationManager.class).cancel(8);
      startForegroundService(
          new Intent(this, Capture.class)
              .putExtra("audio", sound.isChecked())
              .putExtra("hd", full.isChecked())
              .putExtra("rotation", getWindowManager().getDefaultDisplay().getRotation()));
    } catch (Exception e) {
      Capture.message = "Tidak dapat memulai. Periksa izin.";
    }
  }

  public void onRequestPermissionsResult(int n, String[] p, int[] g) {
    super.onRequestPermissionsResult(n, p, g);
    boolean granted = g.length > 0;
    for (int result : g) if (result != 0) granted = false;
    Capture.message =
        granted
            ? "Izin diberikan • Tekan Mulai merekam"
            : "Izin ditolak • Buka Izin & baterai aplikasi";
  }

  Runnable refresh =
      new Runnable() {
        public void run() {
          boolean live = Capture.active;
          play.setVisibility(!live && Capture.latest != null ? View.VISIBLE : View.GONE);
          sound.setEnabled(!live);
          full.setEnabled(!live);
          if (live) {
            sound.setChecked(Capture.mic);
            full.setChecked(Capture.hd);
          }
          status.setText(Capture.message);
          status.setTextColor(live ? 0xffff8679 : GREEN);
          long t =
              live && Capture.since > 0
                  ? (SystemClock.elapsedRealtime() - Capture.since) / 1000
                  : Capture.lastDuration / 1000;
          time.setText(String.format(Locale.US, "%02d:%02d:%02d", t / 3600, t / 60 % 60, t % 60));
          long free = Capture.free();
          int h =
              live && Capture.actualHeight > 0
                  ? Capture.actualHeight
                  : (full.isChecked() ? 1080 : 720);
          long minutes = Policy.minutes(free, h, sound.isChecked());
          info.setText(
              String.format(
                  Locale.US,
                  "%.1f GB kosong   •   %d klip tersimpan\n"
                      + "Perkiraan kapasitas video   %d jam %02d menit",
                  free / 1e9,
                  Capture.count,
                  minutes / 60,
                  minutes % 60));
          if (!Boolean.valueOf(live).equals(action.getTag())) {
            action.setTag(live);
            action.setText(live ? "Berhenti" : "Mulai merekam");
            action.setTextColor(0xff0c1924);
            tint(action, live ? 0xffff8679 : GREEN);
          }
          clock.postDelayed(this, 1000);
        }
      };

  protected void onResume() {
    super.onResume();
    refresh.run();
  }

  protected void onPause() {
    clock.removeCallbacks(refresh);
    super.onPause();
  }
}
