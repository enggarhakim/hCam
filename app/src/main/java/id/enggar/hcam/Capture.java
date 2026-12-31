package id.enggar.hcam;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.hardware.camera2.*;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.util.Size;
import android.view.Surface;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.*;

public class Capture extends Service {
  static volatile boolean active, mic, hd, front;

  Uri tree;

  String lens() {
    return front ? "Depan" : "Belakang";
  }

  static volatile long since;
  static volatile String message = "Siap merekam";
  static final String CHANNEL = "capture";
  static final String NAME = "zxcvasdf";
  static final int PATIENCE = 8000; // Milliseconds without a picture or an answer from the camera.
  static volatile String log = "";

  /** The name the user chose. The system settings always show NAME. */
  static String name(Context c) {
    return c.getSharedPreferences(PREFS, 0).getString("name", NAME);
  }

  static long free() {
    return Environment.getExternalStorageDirectory().getUsableSpace();
  }

  static void channel(Context c) {
    NotificationChannel ch =
        new NotificationChannel(CHANNEL, "Perekaman", NotificationManager.IMPORTANCE_DEFAULT);
    ch.setSound(null, null);
    c.getSystemService(NotificationManager.class).createNotificationChannel(ch);
  }

  static boolean visible(Context c) {
    NotificationManager m = c.getSystemService(NotificationManager.class);
    return m.areNotificationsEnabled() && m.getNotificationChannel(CHANNEL).getImportance() != 0;
  }

  Handler worker;
  HandlerThread thread;
  CameraDevice camera;
  CameraCaptureSession session;
  String cameraId;
  boolean connecting;
  int attempt, heat;
  long asked, pictured;
  MediaCodec encoder;
  Surface surface;
  Sound sound;
  volatile Mp4 file;
  ParcelFileDescriptor descriptor;
  Uri item;
  static volatile int actualHeight;
  static volatile long lastDuration;
  static volatile boolean recovering;
  static volatile Uri latest;
  long opening;
  PowerManager.WakeLock wake;
  static final String PREFS = "session";
  static final int RATE = 44100;

  String guard(Context c) {
    if (!Destination.internal(tree)) return "Pilih folder internal";
    if (tree != null) {
      try {
        if (!Destination.allowed(c, tree)) return "Izin folder hilang. Pilih ulang folder.";
      } catch (Exception e) {
        return "Folder tidak tersedia";
      }
    }
    long space = free();
    return Policy.guard(
        visible(c), space, c.getSystemService(PowerManager.class).getCurrentThermalStatus());
  }

  boolean finished;
  int orientation;
  Size size;

  Notification notice() {
    PendingIntent stop =
        PendingIntent.getService(
            this,
            1,
            new Intent(this, Capture.class).setAction("STOP"),
            PendingIntent.FLAG_IMMUTABLE);
    PendingIntent open =
        PendingIntent.getActivity(
            this,
            2,
            new Intent(this, Main.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE);
    return new Notification.Builder(this, CHANNEL)
        .setSmallIcon(R.drawable.status)
        .setContentTitle(name(this) + " • " + message)
        .setContentText(mic ? "Kamera dan mikrofon" : "Kamera tanpa audio")
        .setCategory(Notification.CATEGORY_SERVICE)
        .setUsesChronometer(since > 0)
        .setWhen(
            System.currentTimeMillis() - (since > 0 ? SystemClock.elapsedRealtime() - since : 0))
        .setContentIntent(open)
        .setOnlyAlertOnce(true)
        .setOngoing(true)
        .setVisibility(Notification.VISIBILITY_PUBLIC)
        .addAction(
            new Notification.Action.Builder(android.R.drawable.ic_media_pause, "Berhenti", stop)
                .build())
        .build();
  }

  public IBinder onBind(Intent i) {
    return null;
  }

  public void onCreate() {
    super.onCreate();
    channel(this);
    thread = new HandlerThread(NAME);
    thread.start();
    worker = new Handler(thread.getLooper());
    wake =
        getSystemService(PowerManager.class)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "hcam:recording");
    wake.setReferenceCounted(false);
  }

  public int onStartCommand(Intent i, int flags, int id) {
    if (i == null || "STOP".equals(i.getAction())) {
      worker.post(() -> end("Sesi selesai"));
      return START_NOT_STICKY;
    }
    if (active) return START_NOT_STICKY;
    tree = Destination.load(this);

    front = i.getBooleanExtra("front", false);
    mic = i.getBooleanExtra("audio", false);
    hd = i.getBooleanExtra("hd", false);
    since = 0;
    actualHeight = 0;
    lastDuration = 0;
    opening = SystemClock.elapsedRealtime();
    message = "Menyiapkan kamera…";
    log = "";
    heat = 0;
    note(lens() + " • Android " + Build.VERSION.RELEASE + " • " + Build.MANUFACTURER + " " + Build.MODEL);
    active = true;
    try {
      int type = ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA;
      if (mic && Build.VERSION.SDK_INT >= 30)
        type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
      startForeground(7, notice(), type);
      // Keep the CPU running with the screen off. Released in end().
      wake.acquire();
      worker.post(() -> openCamera(i.getIntExtra("rotation", 0)));
    } catch (Exception e) {
      worker.post(() -> end("Periksa izin kamera dan mikrofon"));
    }
    return START_NOT_STICKY;
  }

  void openCamera(int rotation) {
    if (finished) return;
    try {
      String issue = guard(this);
      if (issue != null) {
        end(issue);
        return;
      }
      CameraManager manager = getSystemService(CameraManager.class);
      for (String id : manager.getCameraIdList()) {
        CameraCharacteristics c = manager.getCameraCharacteristics(id);
        if (!Integer.valueOf(
                front
                    ? CameraCharacteristics.LENS_FACING_FRONT
                    : CameraCharacteristics.LENS_FACING_BACK)
            .equals(c.get(CameraCharacteristics.LENS_FACING))) continue;
        List<Size> options =
            Arrays.asList(
                c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
                    .getOutputSizes(MediaCodec.class));
        for (Size s : new Size[] {new Size(1920, 1080), new Size(1280, 720), new Size(640, 480)}) {
          if ((hd || s.getHeight() <= 720) && options.contains(s)) {
            size = s;
            break;
          }
        }
        if (size == null) continue;
        actualHeight = size.getHeight();
        orientation =
            Policy.rotation(c.get(CameraCharacteristics.SENSOR_ORIENTATION), rotation, front);
        cameraId = id;
        prepare();
        connect();
        worker.postDelayed(check, 1500);
        return;
      }
    } catch (Exception e) {
      if (cameraId != null) {
        end(tree == null ? "Gagal menyiapkan perekam. Coba 720p." : "Folder tidak dapat ditulis");
        return;
      }
    }
    end(front ? "Kamera depan tidak tersedia" : "Kamera belakang tidak tersedia");
  }

  /** Opens the camera, also again after another app has used it. */
  void connect() {
    long now = SystemClock.elapsedRealtime();
    if (finished || camera != null || (connecting && now - asked < PATIENCE)) return;
    connecting = true;
    asked = now;
    int mine = ++attempt; // Late answers to an older attempt are ignored.
    try {
      getSystemService(CameraManager.class)
          .openCamera(
              cameraId,
              new CameraDevice.StateCallback() {
                public void onOpened(CameraDevice d) {
                  if (finished || mine != attempt) {
                    d.close();
                    return;
                  }
                  connecting = false;
                  camera = d;
                  pictured = SystemClock.elapsedRealtime();
                  stream(d);
                }

                public void onDisconnected(CameraDevice d) {
                  if (mine == attempt) lost(d, "diambil alih sistem atau aplikasi lain");
                  else d.close();
                }

                public void onError(CameraDevice d, int code) {
                  if (mine == attempt) lost(d, "galat " + code);
                  else d.close();
                }
              },
              worker);
    } catch (Exception e) {
      connecting = false; // The periodic check tries again.
    }
  }

  void stream(CameraDevice d) {
    try {
      CaptureRequest.Builder request = d.createCaptureRequest(CameraDevice.TEMPLATE_RECORD);
      request.addTarget(surface);
      d.createCaptureSession(
          Collections.singletonList(surface),
          new CameraCaptureSession.StateCallback() {
            public void onConfigured(CameraCaptureSession s) {
              if (finished || camera != d) return;
              session = s;
              try {
                s.setRepeatingRequest(request.build(), null, worker);
                if (since == 0) since = SystemClock.elapsedRealtime();
                note("Kamera tersambung");
                say("● Merekam • " + lens() + " • " + size.getHeight() + "p");
              } catch (Exception e) {
                lost(d, "sesi " + e);
              }
            }

            public void onConfigureFailed(CameraCaptureSession s) {
              if (camera == d) lost(d, "sesi ditolak");
            }
          },
          worker);
    } catch (Exception e) {
      lost(d, "sesi " + e);
    }
  }

  /** The file stays open, so recording continues in it when the camera is free again. */
  void lost(CameraDevice d, String why) {
    connecting = false;
    try {
      d.close();
    } catch (Exception ignored) {
    }
    if (finished) return;
    // Refused retries have no camera yet. Only a camera that was working is worth a note.
    if (camera != null) note("Kamera terputus: " + why);
    camera = null;
    session = null;
    if (since > 0) say("Menunggu kamera • menyambung ulang");
  }

  void say(String text) {
    message = text;
    getSystemService(NotificationManager.class).notify(7, notice());
  }

  /** Remembers what happened in this session, also when the process is killed. */
  void note(String event) {
    long t = since > 0 ? (SystemClock.elapsedRealtime() - since) / 1000 : 0;
    note(this, String.format(Locale.US, "%02d:%02d:%02d ", t / 3600, t / 60 % 60, t % 60) + event);
  }

  static void note(Context c, String line) {
    String all = log.isEmpty() ? line : log + "\n" + line;
    log = all.length() > 3000 ? all.substring(all.indexOf('\n', all.length() - 3000) + 1) : all;
    c.getSharedPreferences(PREFS, 0).edit().putString("log", log).commit();
  }

  /** What the system says about the end of the previous process. */
  static String exit(Context c) {
    if (Build.VERSION.SDK_INT < 30) return "";
    List<ApplicationExitInfo> last =
        c.getSystemService(ActivityManager.class).getHistoricalProcessExitReasons(null, 0, 1);
    if (last.isEmpty()) return "";
    return " (kode " + last.get(0).getReason() + ", " + last.get(0).getDescription() + ")";
  }

  Runnable check =
      new Runnable() {
        public void run() {
          if (finished) return;
          String issue = guard(Capture.this);
          if (issue != null) {
            end(issue);
            return;
          }
          if (since == 0 && SystemClock.elapsedRealtime() - opening > 15000) {
            end("Kamera tidak merespons");
            return;
          }
          int now = getSystemService(PowerManager.class).getCurrentThermalStatus();
          if (now != heat) note("Suhu tingkat " + now);
          heat = now;
          // Some front cameras go silent without reporting an error. Open them again.
          if (camera != null && SystemClock.elapsedRealtime() - pictured > PATIENCE)
            lost(camera, "tidak mengirim gambar");
          connect();
          worker.postDelayed(this, 3000);
        }
      };

  Uri createItem() throws Exception {
    String name = NAME + "_" + System.currentTimeMillis() + ".mp4";
    if (tree != null) return Destination.create(getContentResolver(), tree, name);
    ContentValues v = new ContentValues();
    v.put("relative_path", "Movies/hCam");
    v.put("_display_name", name);
    v.put("mime_type", "video/mp4");
    Uri result =
        getContentResolver()
            .insert(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), v);
    if (result == null) throw new java.io.IOException("MediaStore");
    return result;
  }

  void prepare() throws Exception {
    item = createItem();
    getSharedPreferences(PREFS, 0).edit().putString("recording", item.toString()).commit();
    descriptor = getContentResolver().openFileDescriptor(item, "rw");
    MediaFormat f = MediaFormat.createVideoFormat("video/avc", size.getWidth(), size.getHeight());
    f.setInteger(
        MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
    f.setInteger(MediaFormat.KEY_BIT_RATE, Policy.rate(actualHeight));
    f.setInteger(MediaFormat.KEY_FRAME_RATE, 30);
    f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2);
    f.setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0);
    encoder = MediaCodec.createEncoderByType("video/avc");
    encoder.setCallback(new Writer(), worker);
    encoder.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
    surface = encoder.createInputSurface();
    encoder.start();
    if (mic) {
      sound = new Sound();
      sound.start();
    }
  }

  final class Writer extends MediaCodec.Callback {
    public void onInputBufferAvailable(MediaCodec c, int index) {}

    public void onOutputFormatChanged(MediaCodec c, MediaFormat f) {
      if (finished || file != null) return;
      try {
        file =
            Mp4.start(
                new FileOutputStream(descriptor.getFileDescriptor()).getChannel(),
                System.currentTimeMillis() / 1000,
                size.getWidth(),
                size.getHeight(),
                orientation,
                bytes(f.getByteBuffer("csd-0")),
                bytes(f.getByteBuffer("csd-1")),
                mic ? RATE : 0);
      } catch (Exception e) {
        end("Penyimpanan gagal");
      }
    }

    public void onOutputBufferAvailable(MediaCodec c, int index, MediaCodec.BufferInfo i) {
      if (finished) return;
      try {
        if (i.size > 0) pictured = SystemClock.elapsedRealtime();
        if (file != null && i.size > 0 && (i.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
          ByteBuffer b = c.getOutputBuffer(index);
          b.position(i.offset).limit(i.offset + i.size);
          file.video(
              b, i.presentationTimeUs, (i.flags & MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0);
        }
        c.releaseOutputBuffer(index, false);
      } catch (IOException e) {
        end("Penyimpanan gagal");
      } catch (RuntimeException e) {
        note("Perekam: " + e);
        end("Gangguan perekam video");
      }
    }

    public void onError(MediaCodec c, MediaCodec.CodecException e) {
      note("Perekam: " + e.getErrorCode() + " " + e.getDiagnosticInfo());
      if (!e.isTransient()) end("Gangguan perekam video");
    }
  }

  static byte[] bytes(ByteBuffer b) {
    byte[] result = new byte[b.remaining()];
    b.duplicate().get(result);
    return result;
  }

  /** Microphone to AAC. Its clock matches the camera frames that reach the encoder. */
  final class Sound extends Thread {
    volatile boolean stop;
    final AudioRecord source;
    final MediaCodec codec;

    Sound() throws IOException {
      super("hcam-audio");
      int mono = AudioFormat.CHANNEL_IN_MONO, pcm = AudioFormat.ENCODING_PCM_16BIT;
      int least = AudioRecord.getMinBufferSize(RATE, mono, pcm);
      source =
          new AudioRecord(
              MediaRecorder.AudioSource.MIC, RATE, mono, pcm, Math.max(least * 2, RATE * 2));
      codec = MediaCodec.createEncoderByType("audio/mp4a-latm");
      MediaFormat f = MediaFormat.createAudioFormat("audio/mp4a-latm", RATE, 1);
      f.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
      f.setInteger(MediaFormat.KEY_BIT_RATE, 96000);
      f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384);
      codec.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
      if (source.getState() != AudioRecord.STATE_INITIALIZED) throw new IOException("Mikrofon");
    }

    public void run() {
      android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO);
      byte[] pcm = new byte[2048];
      AudioTimestamp stamp = new AudioTimestamp();
      MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
      long frames = 0, base = 0, counted = 0;
      try {
        codec.start();
        source.startRecording();
        while (!stop) {
          int n = source.read(pcm, 0, pcm.length);
          if (n <= 0) break;
          long now = System.nanoTime() / 1000;
          if (source.getTimestamp(stamp, AudioTimestamp.TIMEBASE_MONOTONIC)
              == AudioRecord.SUCCESS)
            now = stamp.nanoTime / 1000 + (frames - stamp.framePosition) * 1000000 / RATE;
          // Count samples for a steady clock, and follow the hardware when it drifts.
          long at = base + counted * 1000000 / RATE;
          if (frames == 0 || Math.abs(now - at) > 60000) {
            base = frames == 0 ? now : Math.max(now, at);
            counted = 0;
            at = base;
          }
          frames += n / 2;
          counted += n / 2;
          int in = codec.dequeueInputBuffer(100000);
          if (in >= 0) {
            codec.getInputBuffer(in).put(pcm, 0, n);
            codec.queueInputBuffer(in, 0, n, at, 0);
          }
          for (int out; (out = codec.dequeueOutputBuffer(info, 0)) != -1; ) {
            if (out < 0) continue;
            Mp4 target = file;
            if (target != null
                && info.size > 0
                && (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
              ByteBuffer b = codec.getOutputBuffer(out);
              b.position(info.offset).limit(info.offset + info.size);
              target.audio(b, info.presentationTimeUs);
            }
            codec.releaseOutputBuffer(out, false);
          }
        }
      } catch (Exception e) {
        // Video goes on without sound.
        worker.post(() -> note("Suara berhenti: " + e));
      } finally {
        source.release();
        codec.release();
      }
    }
  }

  static void quietly(Closeable c) {
    try {
      if (c != null) c.close();
    } catch (Exception ignored) {
    }
  }

  void end(String reason) {
    if (finished) return;
    finished = true;
    note(reason);
    worker.removeCallbacks(check);
    if (since > 0) lastDuration = SystemClock.elapsedRealtime() - since;
    message = "Menyimpan…";
    if (camera != null) camera.close();
    if (sound != null) {
      sound.stop = true;
      try {
        sound.join(2000);
      } catch (InterruptedException ignored) {
      }
    }
    if (encoder != null) encoder.release();
    if (surface != null) surface.release();
    boolean saved = false;
    try {
      saved = file != null && file.finish();
    } catch (IOException e) {
      // The fragments already on disk still play.
      saved = true;
      reason += " • Periksa klip terakhir";
    }
    quietly(descriptor);
    if (item != null) {
      done(this, item, saved);
    }
    message = reason;
    if (wake.isHeld()) wake.release();
    stopForeground(STOP_FOREGROUND_REMOVE);
    if (!"Sesi selesai".equals(reason) && visible(this)) {
      PendingIntent open =
          PendingIntent.getActivity(
              this,
              2,
              new Intent(this, Main.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
              PendingIntent.FLAG_IMMUTABLE);
      getSystemService(NotificationManager.class)
          .notify(
              8,
              new Notification.Builder(this, CHANNEL)
                  .setSmallIcon(R.drawable.status)
                  .setContentTitle(name(this) + " berhenti")
                  .setContentText(reason)
                  .setContentIntent(open)
                  .setAutoCancel(true)
                  .build());
    }
    stopSelf();
  }

  /** Records the result of a finished or recovered file and tells the gallery about it. */
  static void done(Context c, Uri u, boolean saved) {
    SharedPreferences p = c.getSharedPreferences(PREFS, 0);
    SharedPreferences.Editor e = p.edit();
    if (u.toString().equals(p.getString("recording", null))) e.remove("recording");
    if (saved) {
      latest = u;
      e.putString("latest", u.toString());
      String path = Destination.path(c, u);
      if (path != null)
        MediaScannerConnection.scanFile(
            c.getApplicationContext(), new String[] {path}, new String[] {"video/mp4"}, null);
    } else {
      Destination.delete(c, u);
    }
    e.commit();
  }

  /** Finishes a file left behind by a dead battery or a forced stop. */
  static void recover(Context c) {
    String value = c.getSharedPreferences(PREFS, 0).getString("recording", null);
    if (active || recovering || value == null) return;
    recovering = true;
    message = "Memulihkan rekaman terakhir…";
    log = c.getSharedPreferences(PREFS, 0).getString("log", "");
    note(c, "Aplikasi dihentikan dari luar" + exit(c));
    new Thread(
            () -> {
              Uri u = Uri.parse(value);
              String result = "Rekaman terputus • tidak ada video";
              try (ParcelFileDescriptor d = c.getContentResolver().openFileDescriptor(u, "rw")) {
                boolean saved =
                    Mp4.recover(
                        new FileInputStream(d.getFileDescriptor()).getChannel(),
                        new FileOutputStream(d.getFileDescriptor()).getChannel());
                if (!saved && d.getStatSize() > 100_000) throw new IOException();
                done(c, u, saved);
                if (saved) result = "Rekaman terputus berhasil dipulihkan";
              } catch (Exception e) {
                // Keep the file: it may still play even without a full index.
                c.getSharedPreferences(PREFS, 0).edit().remove("recording").commit();
                result = "Rekaman terputus • periksa folder video";
              }
              recovering = false;
              if (!active) message = result;
            })
        .start();
  }

  public void onDestroy() {
    worker.post(
        () -> {
          try {
            end("Sesi dihentikan");
          } finally {
            active = false;
            thread.quitSafely();
          }
        });
    super.onDestroy();
  }
}
