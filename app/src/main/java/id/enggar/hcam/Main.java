package id.enggar.hcam;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.*;

public class Main extends Activity {
  LinearLayout panel;
  TextView title, status, time, info;
  Button action, play;
  Button[] look;
  Switch sound, full, front;
  Button folder;
  TextView destination, history;
  static final int PICK = 45, POWER = 46;
  boolean asked;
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

  /** A switch that always names the current choice. */
  Switch toggle(String off, String on, String key, int margin) {
    SharedPreferences prefs = getSharedPreferences(Capture.PREFS, 0);
    Switch s = add(new Switch(this), off, 15, WHITE, margin);
    s.setOnCheckedChangeListener(
        (v, yes) -> {
          v.setText(yes ? on : off);
          prefs.edit().putBoolean(key, yes).apply();
        });
    s.setChecked(prefs.getBoolean(key, false));
    return s;
  }

  /** Two small buttons side by side. */
  Button[] pair(String a, View.OnClickListener x, String b, View.OnClickListener y) {
    LinearLayout row = new LinearLayout(this);
    Button[] both = {button(a, x), button(b, y)};
    for (int i = 0; i < 2; i++) {
      panel.removeView(both[i]);
      both[i].setTextSize(14);
      both[i].setMinHeight(dp(44));
      both[i].setMinimumHeight(dp(44));
      LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
      if (i > 0) p.leftMargin = dp(8);
      row.addView(both[i], p);
    }
    LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
    p.topMargin = dp(8);
    panel.addView(row, p);
    return both;
  }

  boolean unrestricted() {
    return getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName());
  }

  /** The system dialog that exempts the app from battery freezing. */
  void askPower() {
    asked = true;
    try {
      startActivityForResult(
          new Intent(
              Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
              Uri.parse("package:" + getPackageName())),
          POWER);
    } catch (ActivityNotFoundException e) {
      begin();
    }
  }

  public void onCreate(Bundle state) {
    super.onCreate(state);
    Capture.channel(this);
    SharedPreferences prefs = getSharedPreferences(Capture.PREFS, 0);
    if (!Capture.active) Capture.log = prefs.getString("log", "");
    Capture.recover(getApplicationContext());
    if (!Capture.active && !Destination.internal(Destination.load(this))) {
      Destination.choose(this, null);
      Capture.message = "Lokasi diubah ke Movies/hCam";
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
              dp(20) + i.getSystemWindowInsetLeft(),
              dp(14) + i.getSystemWindowInsetTop(),
              dp(20) + i.getSystemWindowInsetRight(),
              dp(14) + i.getSystemWindowInsetBottom());
          return i;
        });
    title = add(new TextView(this), Capture.name(this), 22, WHITE, 0);
    add(new TextView(this), version(), 12, GRAY, 0);
    status = add(new TextView(this), "", 15, GREEN, 12);
    time = add(new TextView(this), "00:00:00", 38, WHITE, 0);
    time.setTypeface(android.graphics.Typeface.MONOSPACE);
    info = add(new TextView(this), "", 13, GRAY, 0);
    action =
        button(
            "Mulai merekam",
            v -> {
              if (Capture.active) startService(new Intent(this, Capture.class).setAction("STOP"));
              else begin();
            });
    front = toggle("Kamera belakang", "Kamera depan", "front", 12);
    full = toggle("Kualitas HD 720p", "Kualitas Full HD 1080p", "hd", 8);
    sound = toggle("Tanpa suara", "Dengan suara", "audio", 8);
    Button[] row = pair("Folder", v -> chooseFolder(), "Putar terakhir", v -> playLast());
    folder = row[0];
    play = row[1];
    pair(
        "Baterai",
        v -> {
          if (unrestricted()) Toast.makeText(this, "Baterai sudah tanpa batas", 0).show();
          else askPower();
        },
        "Izin aplikasi",
        v ->
            settings(
                new Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName()))));
    look = pair("Ganti nama", v -> rename(), "Ganti ikon", v -> chooseIcon());
    destination = add(new TextView(this), "", 12, GRAY, 10);
    showFolder();
    add(
        new TextView(this),
        "Video tidak dienkripsi.",
        12,
        GRAY,
        4);
    history = add(new TextView(this), "", 11, GRAY, 14);
    history.setTextIsSelectable(true);
  }

  /** The launcher's own label is fixed at build time, so a new name goes on a home screen shortcut. */
  void rename() {
    if (Capture.active) return;
    EditText field = new EditText(this);
    field.setSingleLine();
    field.setFilters(new android.text.InputFilter[] {new android.text.InputFilter.LengthFilter(20)});
    field.setText(Capture.name(this));
    field.selectAll();
    new AlertDialog.Builder(this)
        .setTitle("Nama aplikasi")
        .setMessage("Dipakai di aplikasi, notifikasi, dan pintasan layar utama.")
        .setView(field)
        .setNegativeButton("Batal", null)
        .setPositiveButton(
            "Simpan",
            (d, w) -> {
              String name = field.getText().toString().trim();
              if (name.isEmpty()) name = Capture.NAME;
              getSharedPreferences(Capture.PREFS, 0).edit().putString("name", name).apply();
              title.setText(name);
              shortcut(true);
            })
        .show();
  }

  static final int[] ICONS = {R.mipmap.icon, R.mipmap.card};

  int icon() {
    return getSharedPreferences(Capture.PREFS, 0).getInt("icon", 0);
  }

  void chooseIcon() {
    if (Capture.active) return;
    ArrayAdapter<String> list =
        new ArrayAdapter<String>(
            this, android.R.layout.select_dialog_item, new String[] {"Original", "Kartu"}) {
          public View getView(int i, View old, ViewGroup parent) {
            TextView v = (TextView) super.getView(i, old, parent);
            Drawable d = getDrawable(ICONS[i]);
            d.setBounds(0, 0, dp(44), dp(44));
            v.setCompoundDrawablesRelative(d, null, null, null);
            v.setCompoundDrawablePadding(dp(14));
            return v;
          }
        };
    new AlertDialog.Builder(this)
        .setTitle("Ikon aplikasi")
        .setAdapter(list, (d, i) -> setIcon(i))
        .setNegativeButton("Batal", null)
        .show();
  }

  void setIcon(int chosen) {
    if (Capture.active || chosen == icon()) return;
    getSharedPreferences(Capture.PREFS, 0).edit().putInt("icon", chosen).commit();
    // Turn the new launcher entry on first, so the app never disappears from the launcher.
    launcher(chosen, true);
    shortcut(false);
    Toast.makeText(this, "Ikon diganti. Layar utama mungkin perlu beberapa detik.", 1).show();
    launcher(1 - chosen, false);
  }

  /** The two launcher entries in the manifest, in the order of ICONS. */
  ComponentName entry(int i) {
    return new ComponentName(
        getPackageName(), i == 0 ? "id.enggar.hcam.Original" : "id.enggar.hcam.Card");
  }

  void launcher(int i, boolean on) {
    getPackageManager()
        .setComponentEnabledSetting(
            entry(i),
            on
                ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                : PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP);
  }

  /** Updates the home screen shortcut, or offers to add it when there is none yet. */
  void shortcut(boolean offer) {
    ShortcutManager manager = getSystemService(ShortcutManager.class);
    ShortcutInfo info =
        new ShortcutInfo.Builder(this, "main")
            .setShortLabel(Capture.name(this))
            .setIcon(Icon.createWithResource(this, ICONS[icon()]))
            .setIntent(new Intent(this, Main.class).setAction(Intent.ACTION_MAIN))
            .setActivity(entry(icon()))
            .build();
    try {
      for (ShortcutInfo old : manager.getPinnedShortcuts()) {
        if (!old.getId().equals("main")) continue;
        manager.updateShortcuts(Collections.singletonList(info));
        return;
      }
      if (offer && manager.isRequestPinShortcutSupported())
        manager.requestPinShortcut(info, null);
    } catch (IllegalArgumentException | IllegalStateException e) {
      Toast.makeText(this, "Pintasan layar utama tidak dapat diubah", 1).show();
    }
  }

  void playLast() {
    if (Capture.latest == null) return;
    try {
      startActivity(
          new Intent(Intent.ACTION_VIEW)
              .setDataAndType(Capture.latest, "video/mp4")
              .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
    } catch (Exception e) {
      Toast.makeText(this, "Periksa klip di folder penyimpanan", Toast.LENGTH_LONG).show();
    }
  }

  String version() {
    try {
      return "Versi " + getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
    } catch (android.content.pm.PackageManager.NameNotFoundException e) {
      return "";
    }
  }

  void showFolder() {
    destination.setText("Simpan di " + Destination.label(Destination.load(this)));
  }

  void chooseFolder() {
    if (Capture.active) return;
    new AlertDialog.Builder(this)
        .setTitle("Lokasi video baru")
        .setItems(
            new String[] {"Pilih subfolder di memori internal", "Kembali ke Movies/hCam"},
            (d, index) -> {
              if (Capture.active) return;
              if (index == 1) {
                updateFolder(null);
                return;
              }
              try {
                Intent picker =
                    new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                        .putExtra(Intent.EXTRA_LOCAL_ONLY, true)
                        .addFlags(
                            Destination.RW
                                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                                | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
                startActivityForResult(picker, PICK);
              } catch (ActivityNotFoundException e) {
                Capture.message = "Pemilih folder tidak tersedia";
              }
            })
        .setNegativeButton("Batal", null)
        .show();
  }

  protected void onActivityResult(int request, int result, Intent data) {
    super.onActivityResult(request, result, data);
    if (request == POWER && !Capture.active) begin();
    if (request == PICK
        && result == RESULT_OK
        && data != null
        && data.getData() != null
        && !Capture.active) updateFolder(data.getData());
  }

  void updateFolder(Uri uri) {
    try {
      Destination.choose(this, uri);
      showFolder();
      Capture.message = "Folder siap untuk rekaman baru";
    } catch (Exception e) {
      Capture.message = "Pilih subfolder internal dan izinkan akses.";
    }
  }

  void settings(Intent intent) {
    try {
      startActivity(intent);
    } catch (Exception e) {
      Toast.makeText(this, "Buka Setelan → Aplikasi → " + Capture.NAME, Toast.LENGTH_LONG).show();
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
    if (!asked && !unrestricted()) {
      askPower();
      return;
    }
    try {
      getSystemService(NotificationManager.class).cancel(8);
      startForegroundService(
          new Intent(this, Capture.class)
              .putExtra("audio", sound.isChecked())
              .putExtra("front", front.isChecked())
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
            : "Izin ditolak • Buka Izin aplikasi";
  }

  Runnable refresh =
      new Runnable() {
        public void run() {
          boolean live = Capture.active;
          play.setEnabled(!live && Capture.latest != null);
          play.setAlpha(play.isEnabled() ? 1 : .4f);
          folder.setAlpha(live ? .4f : 1);
          front.setEnabled(!live);
          folder.setEnabled(!live);
          for (Button b : look) {
            b.setEnabled(!live);
            b.setAlpha(live ? .4f : 1);
          }
          if (live) front.setChecked(Capture.front);
          sound.setEnabled(!live);
          full.setEnabled(!live);
          if (live) {
            sound.setChecked(Capture.mic);
            full.setChecked(Capture.hd);
          }
          String log = Capture.log.isEmpty() ? "" : "Catatan sesi terakhir\n" + Capture.log;
          if (!log.contentEquals(history.getText())) history.setText(log);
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
                  "%.1f GB kosong • cukup untuk %d jam %02d menit",
                  free / 1e9,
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
