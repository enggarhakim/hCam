package id.enggar.hcam;

public final class PolicyTest {
  private static int checks;

  private static void check(boolean value) {
    if (!value) throw new AssertionError("Failed at case " + (checks + 1));
    checks++;
  }

  public static void main(String[] args) {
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
    check(Policy.internal("primary:Movies/hCam"));
    check(!Policy.internal("ABCD-1234:Movies"));
    check(!Policy.internal("primary:"));
    check(!Policy.internal(null));
    System.out.println(checks + " checks passed");
  }
}
