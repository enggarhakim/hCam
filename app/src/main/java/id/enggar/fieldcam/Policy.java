package id.enggar.fieldcam;

// Pure Java rules shared by the recorder, UI and host tests.
final class Policy {
  static final long RESERVE = 200_000_000L;

  // One long file per session. Just below the 4 GB limit of 32-bit MP4 offsets:
  // about 2 hours at 720p and 1 hour at 1080p before a file switch is needed.
  static final long CLIP_LIMIT = 3_800_000_000L;

  static boolean internal(String id) {
    return id != null && id.startsWith("primary:") && id.length() > 8;
  }

  static long retryDelay(int failures) {
    return failures == 1 ? 400 : failures == 2 ? 1200 : -1;
  }

  static boolean continueClip(boolean stopped, boolean cameraOpen, String issue) {
    return !stopped && cameraOpen && issue == null;
  }

  static int rate(int height) {
    return height >= 1080 ? 8_000_000 : height >= 720 ? 4_000_000 : 2_000_000;
  }

  static long minutes(long bytes, int height, boolean audio) {
    return Math.max(0L, bytes - RESERVE) / ((rate(height) + (audio ? 96000 : 0)) * 60L / 8);
  }

  static int rotation(int sensor, int display, boolean front) {
    return (sensor + (front ? 90 : -90) * display + 360) % 360;
  }

  static String guard(boolean visible, long bytes, int thermal) {
    if (!visible) return "Notifikasi dinonaktifkan";
    if (bytes <= RESERVE) return "Ruang hampir habis";
    if (thermal >= 4) return "Suhu perangkat kritis";
    return null;
  }
}
