package id.enggar.fieldcam;

public final class PolicyTest {
  private static int checks;

  private static void check(boolean value) {
    if (!value) throw new AssertionError("Failed at case " + (checks + 1));
    checks++;
  }

  public static void main(String[] args) {
    check(Policy.limit(480) == 75_000_000L);
    check(Policy.limit(720) == 150_000_000L);
    check(Policy.limit(1080) == 300_000_000L);
    check(Policy.minutes(0, 720, false) == 0);
    check(Policy.minutes(200_000_000L, 720, true) == 0);
    check(Policy.minutes(2_000_000_000L, 720, false) == 60);
    check(Policy.minutes(2_000_000_000L, 1080, false) == 30);
    check(Policy.minutes(2_000_000_000L, 720, true) == 58);
    check(Policy.minutes(256_000_000_000L, 1080, true) > 4000);
    check(Policy.guard(false, 999_000_000L, 0) != null);
    check(Policy.guard(true, 200_000_000L, 0) != null);
    check(Policy.guard(true, 200_000_001L, 3) == null);
    check(Policy.guard(true, 900_000_000L, 4) != null);
    check(Policy.guard(true, 900_000_000L, 6) != null);
    for (int i = 0; i < 4; i++) {
      check(Policy.rotation(90, i, false) == new int[] {90, 0, 270, 180}[i]);
      check(Policy.rotation(270, i, false) == new int[] {270, 180, 90, 0}[i]);
      check(Policy.rotation(270, i, true) == new int[] {270, 0, 90, 180}[i]);
      check(Policy.rotation(90, i, true) == new int[] {90, 180, 270, 0}[i]);
    }
    check(Policy.internal("primary:Movies/FieldCam"));
    check(!Policy.internal("ABCD-1234:Movies"));
    check(!Policy.internal("primary:"));
    check(!Policy.internal(null));
    check(Policy.retryDelay(1) == 400);
    check(Policy.retryDelay(2) == 1200);
    check(Policy.retryDelay(3) < 0);
    for (int i = 0; i < 16; i++) {
      boolean stop = (i & 1) != 0;
      boolean open = (i & 2) != 0;
      boolean saved = (i & 4) != 0;
      String issue = (i & 8) != 0 ? "Ruang hampir habis" : null;
      check(Policy.continueClip(stop, open, saved, issue) == (i == 6));
    }
    System.out.println(checks + " checks passed");
  }
}
