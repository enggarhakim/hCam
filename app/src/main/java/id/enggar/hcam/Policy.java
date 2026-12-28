package id.enggar.hcam;

// Pure Java rules shared by the recorder, UI and host tests.
final class Policy {
  static final long RESERVE = 200_000_000L;

  static boolean internal(String id) {
    return id != null && id.startsWith("primary:") && id.length() > 8;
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
