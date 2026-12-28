package id.enggar.fieldcam;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.hardware.camera2.*;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.util.Size;
import android.view.Surface;
import java.util.*;

public class Capture extends Service {
  static volatile boolean active, mic, hd, front;

  Uri tree;
  volatile boolean stopRequested;
  boolean queued;
  final Set<Uri> pendingGallery = new LinkedHashSet<>();

  String lens() {
    return front ? "Depan" : "Belakang";
  }

  static volatile long since;
  static volatile int count;
  static volatile String message = "Siap merekam";
  static final String CHANNEL = "capture";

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
  MediaRecorder recorder;
  Uri item, next;
  static volatile int actualHeight;
  static volatile long lastDuration;
  static volatile Uri latest;
  long opening;
  boolean saveError;
  PowerManager.WakeLock wake;
  static final String PREFS = "session";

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

  boolean recording, finished;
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
        .setContentTitle("hcam • " + message)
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
    thread = new HandlerThread("hcam");
    thread.start();
    worker = new Handler(thread.getLooper());
    wake =
        getSystemService(PowerManager.class)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "hcam:recording");
    wake.setReferenceCounted(false);
  }

  public int onStartCommand(Intent i, int flags, int id) {
    if (i == null || "STOP".equals(i.getAction())) {
      stopRequested = true;
      worker.post(() -> end("Sesi selesai"));
      return START_NOT_STICKY;
    }
    if (active) return START_NOT_STICKY;
    tree = Destination.load(this);

    front = i.getBooleanExtra("front", false);
    mic = i.getBooleanExtra("audio", false);
    hd = i.getBooleanExtra("hd", false);
    count = 0;
    since = 0;
    actualHeight = 0;
    lastDuration = 0;
    opening = SystemClock.elapsedRealtime();
    message = "Menyiapkan kamera…";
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
                    .getOutputSizes(MediaRecorder.class));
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
        manager.openCamera(
            id,
            new CameraDevice.StateCallback() {
              public void onOpened(CameraDevice d) {
                if (finished) {
                  d.close();
                  return;
                }
                camera = d;
                clip();
              }

              public void onDisconnected(CameraDevice d) {
                end("Kamera terputus");
                d.close();
              }

              public void onError(CameraDevice d, int code) {
                end("Kamera tidak tersedia (" + code + ")");
                d.close();
              }
            },
            worker);
        worker.postDelayed(check, 1500);
        return;
      }
    } catch (Exception ignored) {
    }
    end(front ? "Kamera depan tidak tersedia" : "Kamera belakang tidak tersedia");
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
          if (!recording && SystemClock.elapsedRealtime() - opening > 15000) {
            end("Kamera tidak merespons");
            return;
          }
          worker.postDelayed(this, 3000);
        }
      };

  Uri createItem() throws Exception {
    String name = "hcam_" + System.currentTimeMillis() + "_" + (count + 1) + ".mp4";
    if (tree != null) return Destination.create(getContentResolver(), tree, name);
    ContentValues v = new ContentValues();
    v.put("relative_path", "Movies/FieldCam");
    v.put("_display_name", name);
    v.put("mime_type", "video/mp4");
    v.put("is_pending", 1);
    Uri result =
        getContentResolver()
            .insert(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), v);
    if (result == null) throw new java.io.IOException("MediaStore");
    return result;
  }

  // Only queue while this exact file and recorder are still active.
  void prepareNext(MediaRecorder r, Uri current, int failures) {
    if (finished || stopRequested || r != recorder || !recording || queued || !current.equals(item))
      return;
    try {
      if (next == null) next = createItem();
      try (ParcelFileDescriptor fd = getContentResolver().openFileDescriptor(next, "rw")) {
        r.setNextOutputFile(fd.getFileDescriptor());
        queued = true;
      }
    } catch (Exception e) {
      long delay = Policy.retryDelay(failures + 1);
      if (!queued && delay > 0)
        worker.postDelayed(() -> prepareNext(r, current, failures + 1), delay);
      // Keep writing the current clip. A hard limit is handled below.
    }
  }

  void onInfo(MediaRecorder r, int what, int extra) {
    if (finished || r != recorder || !recording) return;
    if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_APPROACHING) {
      prepareNext(r, item, 0);
    } else if (what == MediaRecorder.MEDIA_RECORDER_INFO_NEXT_OUTPUT_FILE_STARTED) {
      if (next == null) {
        end("Pergantian klip gagal");
        return;
      }
      Uri previous = item;
      item = next;
      next = null;
      queued = false;
      publish(previous);
    } else if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED) {
      // Some devices stop at the size limit despite the queued output.
      // Continue a user-started session. A bad clip is reported when the session ends.
      message = "Mengganti klip…";
      int before = count;
      closeWriter();
      String issue = guard(this);
      if (count == before) saveError = true;
      if (!Policy.continueClip(stopRequested, camera != null, issue)) {
        end(stopRequested ? "Sesi selesai" : issue != null ? issue : "Kamera terputus");
        return;
      }
      opening = SystemClock.elapsedRealtime();
      worker.post(
          () -> {
            if (finished || stopRequested) return;
            String problem = guard(this);
            if (problem == null) clip();
            else end(problem);
          });
    }
  }

  void clip() {
    if (finished || stopRequested) return;
    try {
      item = createItem();
      MediaRecorder r = new MediaRecorder();
      recorder = r;
      r.setOnErrorListener(
          (obj, w, e) ->
              worker.post(
                  () -> {
                    if (obj == recorder) end("Gangguan perekaman");
                  }));
      if (mic) r.setAudioSource(MediaRecorder.AudioSource.MIC);
      r.setVideoSource(MediaRecorder.VideoSource.SURFACE);
      r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
      r.setVideoEncodingBitRate(Policy.rate(actualHeight));
      r.setOnInfoListener(this::onInfo);
      r.setMaxFileSize(Policy.CLIP_LIMIT);
      r.setVideoFrameRate(30);
      r.setVideoSize(size.getWidth(), size.getHeight());
      r.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
      if (mic) {
        r.setAudioEncodingBitRate(96000);
        r.setAudioSamplingRate(44100);
        r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
      }
      r.setOrientationHint(orientation);
      try (ParcelFileDescriptor fd = getContentResolver().openFileDescriptor(item, "rw")) {
        r.setOutputFile(fd.getFileDescriptor());
        r.prepare();
      }
      Surface target = r.getSurface();
      CaptureRequest.Builder req = camera.createCaptureRequest(CameraDevice.TEMPLATE_RECORD);
      req.addTarget(target);
      camera.createCaptureSession(
          Collections.singletonList(target),
          new CameraCaptureSession.StateCallback() {
            public void onConfigured(CameraCaptureSession s) {
              if (finished || stopRequested || recorder != r) {
                s.close();
                return;
              }
              session = s;
              try {
                s.setRepeatingRequest(req.build(), null, worker);
                r.start();
                recording = true;
                if (since == 0) since = SystemClock.elapsedRealtime();
                message = "● Merekam • " + lens() + " • " + size.getHeight() + "p";
                getSystemService(NotificationManager.class).notify(7, notice());
                getSharedPreferences(PREFS, 0).edit().putBoolean("inProgress", true).apply();
              } catch (Exception e) {
                end("Gagal merekam. Coba mode 720p.");
              }
            }

            public void onConfigureFailed(CameraCaptureSession s) {
              s.close();
              if (recorder == r) end("Konfigurasi kamera gagal");
            }
          },
          worker);
    } catch (Exception e) {
      end(
          tree == null
              ? "Gagal menyiapkan klip. Periksa izin dan ruang."
              : "Tidak dapat merekam ke folder ini. Pilih ulang folder atau cek ruang.");
    }
  }

  void publish(Uri u) {
    if (u == null) return;
    latest = u;
    count++;
    getSharedPreferences(PREFS, 0).edit().putString("latest", u.toString()).apply();
    if (tree == null && !showInGallery(u)) {
      pendingGallery.add(u);
      retryGallery(u, 1);
    }
  }

  boolean showInGallery(Uri u) {
    try {
      ContentValues v = new ContentValues();
      v.put("is_pending", 0);
      return getContentResolver().update(u, v, null, null) == 1;
    } catch (Exception e) {
      return false;
    }
  }

  void retryGallery(Uri u, int failures) {
    long delay = Policy.retryDelay(failures);
    if (delay < 0 || finished) return;
    worker.postDelayed(
        () -> {
          if (finished || !pendingGallery.contains(u)) return;
          if (showInGallery(u)) pendingGallery.remove(u);
          else retryGallery(u, failures + 1);
        },
        delay);
  }

  // At shutdown a file switch may have happened just before its callback.
  // Validate both outputs after release. Never discard a non-empty clip.
  void inspect(Uri u) {
    if (u == null) return;
    try {
      long length;
      try (ParcelFileDescriptor fd = getContentResolver().openFileDescriptor(u, "r")) {
        length = fd.getStatSize();
      }
      if (length == 0) {
        if (tree != null)
          android.provider.DocumentsContract.deleteDocument(getContentResolver(), u);
        else getContentResolver().delete(u, null, null);
        return;
      }
      android.media.MediaMetadataRetriever probe = new android.media.MediaMetadataRetriever();
      try {
        probe.setDataSource(this, u);
        if (!"yes"
            .equals(
                probe.extractMetadata(
                    android.media.MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO))) {
          saveError = true;
          return;
        }
      } finally {
        probe.release();
      }
      publish(u);
    } catch (Exception e) {
      saveError = true;
    }
  }

  void closeWriter() {
    boolean had = recording;
    recording = false;
    if (session != null)
      try {
        session.stopRepeating();
      } catch (Exception ignored) {
      }
    if (recorder != null) {
      if (had)
        try {
          recorder.stop();
        } catch (Exception ignored) {
        }
      try {
        recorder.release();
      } catch (Exception ignored) {
      }
      recorder = null;
    }
    if (session != null)
      try {
        session.close();
      } catch (Exception ignored) {
      }
    session = null;
    inspect(item);
    inspect(next);
    item = null;
    next = null;
    queued = false;
  }

  void end(String reason) {
    if (finished) return;
    finished = true;
    worker.removeCallbacks(check);
    boolean had = recording;
    if (had) lastDuration = SystemClock.elapsedRealtime() - since;
    message = "Menyimpan…";
    int before = count;
    closeWriter();
    if (camera != null)
      try {
        camera.close();
      } catch (Exception ignored) {
      }
    for (Uri uri : pendingGallery)
      if (!showInGallery(uri)) reason = "Sebagian klip belum tampil di galeri";
    if (saveError || (had && count == before)) reason += " • Periksa klip terakhir";
    message = reason;
    getSharedPreferences(PREFS, 0).edit().putBoolean("inProgress", false).apply();
    if (wake.isHeld()) wake.release();
    stopForeground(STOP_FOREGROUND_REMOVE);
    if (!"Sesi selesai".equals(reason) && visible(this)) {
      try {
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
                    .setContentTitle("hcam berhenti")
                    .setContentText(reason)
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .build());
      } catch (Exception ignored) {
      }
    }
    stopSelf();
  }

  public void onDestroy() {
    stopRequested = true;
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
