package id.enggar.hcam;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.*;

/** Usage: Mp4Test video.h264 audio.adts folder. Writes complete, cut and recovered files. */
public final class Mp4Test {
  static List<byte[]> pictures(byte[] d) {
    List<byte[]> all = new ArrayList<>();
    int start = 0;
    boolean picture = false;
    for (int i = 0; i + 4 < d.length; i++) {
      if (d[i] != 0 || d[i + 1] != 0 || d[i + 2] != 1) continue;
      int type = d[i + 3] & 31;
      int cut = i > 0 && d[i - 1] == 0 ? i - 1 : i;
      // A new picture starts at SPS, or at a slice whose first_mb is 0.
      boolean first = type == 7 || type == 9 || ((type == 1 || type == 5) && (d[i + 4] & 128) != 0);
      if (first && picture) {
        all.add(Arrays.copyOfRange(d, start, cut));
        start = cut;
        picture = false;
      }
      if (type == 1 || type == 5) picture = true;
    }
    all.add(Arrays.copyOfRange(d, start, d.length));
    return all;
  }

  static byte[] nal(byte[] d, int wanted) {
    for (int i = 0; i + 3 < d.length; i++)
      if (d[i] == 0 && d[i + 1] == 0 && d[i + 2] == 1 && (d[i + 3] & 31) == wanted) {
        int j = i + 3;
        while (j + 2 < d.length && !(d[j] == 0 && d[j + 1] == 0 && d[j + 2] <= 1)) j++;
        return Arrays.copyOfRange(d, i, j);
      }
    throw new AssertionError("NAL " + wanted);
  }

  static void check(boolean ok, String what) {
    if (!ok) throw new AssertionError(what);
  }

  public static void main(String[] a) throws Exception {
    byte[] h264 = Files.readAllBytes(Paths.get(a[0])), adts = Files.readAllBytes(Paths.get(a[1]));
    Path dir = Paths.get(a[2]);
    List<byte[]> frames = pictures(h264);
    List<byte[]> sound = new ArrayList<>();
    for (int p = 0; p + 7 < adts.length; ) {
      int n = (adts[p + 3] & 3) << 11 | (adts[p + 4] & 255) << 3 | (adts[p + 5] & 255) >> 5;
      sound.add(Arrays.copyOfRange(adts, p + 7, p + n));
      p += n;
    }
    Path full = dir.resolve("full.mp4"), live = dir.resolve("live.mp4");
    try (RandomAccessFile f = new RandomAccessFile(full.toFile(), "rw")) {
      Mp4 m =
          Mp4.start(f.getChannel(), 1798400000L, 640, 360, 90, nal(h264, 7), nal(h264, 8), 44100);
      long base = 5_000_000_000L;
      int s = 0;
      for (int i = 0; i < frames.size(); i++) {
        long us = base + i * 1_000_000L / 30;
        boolean key = false;
        byte[] d = frames.get(i);
        for (int k = 0; k + 3 < d.length; k++)
          if (d[k] == 0 && d[k + 1] == 0 && d[k + 2] == 1 && (d[k + 3] & 31) == 5) key = true;
        m.video(ByteBuffer.wrap(d), us, key);
        for (; s < sound.size() && base + s * 1024_000_000L / 44100 <= us; s++)
          m.audio(ByteBuffer.wrap(sound.get(s)), base + s * 1024_000_000L / 44100);
      }
      Files.copy(full, live);
      check(m.finish(), "finish");
    }
    byte[] raw = Files.readAllBytes(live);
    Random random = new Random(7);
    for (int i = 0; i < 40; i++) {
      int cut = i == 0 ? raw.length : raw.length / 6 + random.nextInt(raw.length * 5 / 6);
      byte[] part = Arrays.copyOf(raw, cut);
      if (i % 4 == 3) part = Arrays.copyOf(part, cut + 5000); // A power cut can leave zeros.
      Files.write(dir.resolve("cut" + i + ".mp4"), part);
      Path fixed = dir.resolve("fixed" + i + ".mp4");
      Files.write(fixed, part);
      try (RandomAccessFile f = new RandomAccessFile(fixed.toFile(), "rw")) {
        check(Mp4.recover(f.getChannel(), f.getChannel()), "recover " + i);
        long size = f.length();
        check(Mp4.recover(f.getChannel(), f.getChannel()) && f.length() == size, "twice " + i);
      }
    }
    for (int cut : new int[] {0, 20, 47, 60, 300}) {
      Path p = dir.resolve("tiny.mp4");
      Files.write(p, Arrays.copyOf(raw, cut));
      try (FileChannel c =
          FileChannel.open(p, StandardOpenOption.READ, StandardOpenOption.WRITE)) {
        check(!Mp4.recover(c, c), "tiny " + cut);
      }
    }
    System.out.println(frames.size() + " frames, " + sound.size() + " audio packets, 40 cuts passed");
  }
}
