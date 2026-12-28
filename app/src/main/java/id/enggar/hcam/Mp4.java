package id.enggar.hcam;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.util.Arrays;

/**
 * MP4 writer that survives a crash. Complete fragments reach the disk every few seconds, so a file
 * that is cut off anywhere still plays up to its last fragment. finish() then adds a normal index
 * and hides the fragments inside one big mdat, which makes the file an ordinary, seekable MP4.
 */
final class Mp4 {
  static final int VIDEO_SCALE = 90000;
  private static final int HOLE = 32, HEADER = 48; // After ftyp: a 16-byte box that becomes mdat.
  private static final int KEY = 0x02000000, DELTA = 0x01010000;

  /** Growing byte buffer with helpers for nested boxes. */
  private static final class Out {
    byte[] b = new byte[4096];
    int n;

    Out room(int more) {
      if (n + more > b.length) b = Arrays.copyOf(b, Math.max(b.length * 2, n + more));
      return this;
    }

    Out u8(int v) {
      room(1).b[n++] = (byte) v;
      return this;
    }

    Out u16(int v) {
      return u8(v >> 8).u8(v);
    }

    Out u32(long v) {
      return u16((int) (v >> 16)).u16((int) v);
    }

    Out u64(long v) {
      return u32(v >> 32).u32(v);
    }

    Out bytes(byte[] v) {
      room(v.length);
      System.arraycopy(v, 0, b, n, v.length);
      n += v.length;
      return this;
    }

    Out zero(int count) {
      room(count);
      Arrays.fill(b, n, n + count, (byte) 0);
      n += count;
      return this;
    }

    Out tag(String s) {
      for (int i = 0; i < 4; i++) u8(s.charAt(i));
      return this;
    }

    int open(String type) {
      u32(0).tag(type);
      return n - 8;
    }

    int open(String type, int version, int flags) {
      int at = open(type);
      u32((long) version << 24 | flags);
      return at;
    }

    void set(int at, int v) {
      for (int i = 0; i < 4; i++) b[at + i] = (byte) (v >> 24 - 8 * i);
    }

    void close(int at) {
      set(at, n - at);
    }
  }

  private static final class Ints {
    int[] a = new int[1024];
    int n;

    void add(int v) {
      if (n == a.length) a = Arrays.copyOf(a, n * 2);
      a[n++] = v;
    }
  }

  private static final class Track {
    int id, scale, width, height;
    boolean video;
    byte[] matrix, stsd;
    // Samples already on disk.
    final Ints size = new Ints(), duration = new Ints(), keys = new Ints(), perChunk = new Ints();
    long[] chunks = new long[256];
    long written; // Decode time reached on disk.
    // Samples waiting for the next fragment. The last one has no duration yet.
    Out data = new Out();
    Ints waiting = new Ints(), flags = new Ints();
    long[] time = new long[256];

    void sample(int bytes, int length, boolean key) {
      size.add(bytes);
      duration.add(length);
      if (video && key) keys.add(size.n);
      written += length;
    }

    void chunk(long offset, int count) {
      if (perChunk.n == chunks.length) chunks = Arrays.copyOf(chunks, perChunk.n * 2);
      chunks[perChunk.n] = offset;
      perChunk.add(count);
    }
  }

  private final FileChannel out;
  private final Track[] tracks;
  private final long created;
  private long end, zero = -1;
  private int sequence;
  private boolean closed;

  private Mp4(FileChannel out, long created, Track[] tracks) {
    this.out = out;
    this.created = created;
    this.tracks = tracks;
  }

  /** Starts a file. rate 0 means no audio. sps and pps may include their start codes. */
  static Mp4 start(
      FileChannel out, long unixSeconds, int w, int h, int rotation, byte[] sps, byte[] pps, int rate)
      throws IOException {
    Track v = new Track();
    v.id = 1;
    v.video = true;
    v.scale = VIDEO_SCALE;
    v.width = w;
    v.height = h;
    v.matrix = matrix(rotation, w, h);
    v.stsd = avc(w, h, strip(sps), strip(pps));
    Track a = new Track();
    a.id = 2;
    a.scale = rate;
    a.matrix = matrix(0, 0, 0);
    if (rate > 0) a.stsd = aac(rate);
    Mp4 m =
        new Mp4(out, unixSeconds + 2082844800L, rate > 0 ? new Track[] {v, a} : new Track[] {v});
    Out o = new Out();
    int box = o.open("ftyp");
    o.tag("isom").u32(512).tag("isom").tag("iso6").tag("avc1").tag("mp41");
    o.close(box);
    o.u32(16).tag("free").u64(0);
    m.moov(o, true);
    m.append(o);
    out.force(true);
    return m;
  }

  synchronized void video(ByteBuffer annexB, long us, boolean key) throws IOException {
    if (closed || (zero < 0 && !key)) return;
    if (zero < 0) zero = us;
    Track t = tracks[0];
    int before = t.data.n;
    byte[] in = new byte[annexB.remaining()];
    annexB.get(in);
    int from = next(in, 0);
    while (from < in.length) {
      int to = next(in, from), stop = to;
      if (to < in.length || startsAt(in, to - 3)) stop = to - 3;
      while (stop > from && in[stop - 1] == 0) stop--;
      t.data.u32(stop - from).room(stop - from);
      System.arraycopy(in, from, t.data.b, t.data.n, stop - from);
      t.data.n += stop - from;
      from = to;
    }
    queue(t, before, us, key);
    if (key && t.waiting.n > 1) flush(false);
  }

  synchronized void audio(ByteBuffer frame, long us) throws IOException {
    if (closed || zero < 0 || us < zero || tracks.length < 2) return;
    Track t = tracks[1];
    int before = t.data.n, length = frame.remaining();
    t.data.room(length);
    frame.get(t.data.b, before, length);
    t.data.n += length;
    queue(t, before, us, true);
  }

  private void queue(Track t, int before, long us, boolean key) throws IOException {
    int i = t.waiting.n;
    if (i == t.time.length) t.time = Arrays.copyOf(t.time, i * 2);
    long at = ((us - zero) * t.scale + 500000) / 1000000;
    if (i == 0 && t.size.n == 0) at = 0;
    t.time[i] = i > 0 ? Math.max(at, t.time[i - 1] + 1) : at;
    t.waiting.add(t.data.n - before);
    t.flags.add(key ? KEY : DELTA);
    // Normally a key frame triggers the flush. This covers a paused camera.
    if (t.time[i] - t.time[0] > 3L * t.scale) flush(false);
  }

  /** Writes waiting samples as one fragment. The newest sample stays until its length is known. */
  private void flush(boolean last) throws IOException {
    Out o = new Out();
    int moof = o.open("moof");
    int box = o.open("mfhd", 0, 0);
    o.u32(++sequence);
    o.close(box);
    int[] count = new int[tracks.length], bytes = new int[tracks.length], patch = count.clone();
    int total = 0;
    for (int k = 0; k < tracks.length; k++) {
      Track t = tracks[k];
      count[k] = last ? t.waiting.n : Math.max(0, t.waiting.n - 1);
      if (count[k] == 0) continue;
      int traf = o.open("traf");
      box = o.open("tfhd", 0, 0x020000);
      o.u32(t.id);
      o.close(box);
      box = o.open("tfdt", 1, 0);
      o.u64(t.time[0]);
      o.close(box);
      box = o.open("trun", 0, 0x701);
      o.u32(count[k]);
      patch[k] = o.n;
      o.u32(0);
      for (int i = 0; i < count[k]; i++) {
        o.u32(length(t, i)).u32(t.waiting.a[i]).u32(t.flags.a[i]);
        bytes[k] += t.waiting.a[i];
      }
      o.close(box);
      o.close(traf);
      total += bytes[k];
    }
    if (total == 0) return;
    o.close(moof);
    int at = o.n + 8;
    for (int k = 0; k < tracks.length; k++) {
      if (count[k] > 0) o.set(patch[k], at);
      at += bytes[k];
    }
    o.u32(total + 8).tag("mdat").room(total);
    long offset = end + o.n;
    for (int k = 0; k < tracks.length; k++) {
      System.arraycopy(tracks[k].data.b, 0, o.b, o.n, bytes[k]);
      o.n += bytes[k];
    }
    append(o);
    out.force(false);
    for (int k = 0; k < tracks.length; k++) {
      Track t = tracks[k];
      if (count[k] == 0) continue;
      t.chunk(offset, count[k]);
      offset += bytes[k];
      for (int i = 0; i < count[k]; i++)
        t.sample(t.waiting.a[i], length(t, i), t.flags.a[i] == KEY);
      int rest = t.waiting.n - count[k];
      System.arraycopy(t.data.b, bytes[k], t.data.b, 0, t.data.n -= bytes[k]);
      System.arraycopy(t.waiting.a, count[k], t.waiting.a, 0, rest);
      System.arraycopy(t.flags.a, count[k], t.flags.a, 0, rest);
      System.arraycopy(t.time, count[k], t.time, 0, rest);
      t.waiting.n = t.flags.n = rest;
    }
  }

  private static int length(Track t, int i) {
    if (i + 1 < t.waiting.n) return (int) (t.time[i + 1] - t.time[i]);
    return t.video ? VIDEO_SCALE / 30 : 1024;
  }

  /** Returns false when nothing was recorded. */
  synchronized boolean finish() throws IOException {
    if (closed) return true;
    closed = true;
    flush(true);
    return index();
  }

  private boolean index() throws IOException {
    if (tracks[0].size.n == 0) return false;
    long media = end;
    out.truncate(end);
    Out o = new Out();
    moov(o, false);
    append(o);
    out.force(true);
    // One small write turns the fragments into plain media data.
    o = new Out();
    o.u32(1).tag("mdat").u64(media - HOLE);
    write(o, HOLE);
    out.force(true);
    return true;
  }

  private void append(Out o) throws IOException {
    write(o, end);
    end += o.n;
  }

  private void write(Out o, long at) throws IOException {
    ByteBuffer b = ByteBuffer.wrap(o.b, 0, o.n);
    while (b.hasRemaining()) at += out.write(b, at);
  }

  // ---- Recovery of a file that was cut off ----

  /** Indexes an interrupted file. Returns false when it holds no usable video. */
  static boolean recover(FileChannel in, FileChannel out) throws IOException {
    long length = in.size();
    if (length < HEADER + 8) return false;
    ByteBuffer head = read(in, HOLE, 24);
    if (type(head, 4).equals("mdat")) return true; // Already complete.
    if (!type(head, 4).equals("free") || !type(head, 20).equals("moov")) return false;
    int size = head.getInt(16);
    if (size < 8 || HEADER + (long) size > length) return false;
    ByteBuffer moov = read(in, HEADER, size);
    Track[] tracks = new Track[2];
    int count = 0;
    long created = 0;
    for (int p = 8; p < size; p += moov.getInt(p)) {
      if (moov.getInt(p) < 8) return false;
      if (type(moov, p + 4).equals("mvhd")) created = moov.getLong(p + 12);
      if (!type(moov, p + 4).equals("trak") || count == 2) continue;
      Track t = tracks[count++] = new Track();
      int tkhd = find(moov, p, "tkhd"), mdia = find(moov, p, "mdia");
      int stbl = find(moov, find(moov, mdia, "minf"), "stbl"), stsd = find(moov, stbl, "stsd");
      t.id = moov.getInt(tkhd + 28);
      t.matrix = slice(moov, tkhd + 60, 36);
      t.width = moov.getInt(tkhd + 96) >>> 16;
      t.height = moov.getInt(tkhd + 100) >>> 16;
      t.scale = moov.getInt(find(moov, mdia, "mdhd") + 28);
      t.stsd = slice(moov, stsd, moov.getInt(stsd));
      t.video = t.id == 1;
    }
    if (count == 0) return false;
    Mp4 m = new Mp4(out, created, Arrays.copyOf(tracks, count));
    m.end = HEADER + (long) size;
    while (m.end + 16 <= length && m.fragment(in, length)) {}
    return m.index();
  }

  private boolean fragment(FileChannel in, long length) throws IOException {
    ByteBuffer head = read(in, end, 8);
    int size = head.getInt(0);
    if (!type(head, 4).equals("moof") || size < 24 || end + size + 8 > length) return false;
    ByteBuffer moof = read(in, end, size + 8);
    long media = moof.getInt(size) - 8L, used = 0;
    if (!type(moof, size + 4).equals("mdat") || end + size + 8 + media > length) return false;
    // Check everything before using any of it.
    for (int pass = 0; pass < 2; pass++) {
      for (int p = 8; p < size; p += moof.getInt(p)) {
        if (moof.getInt(p) < 8) return false;
        if (!type(moof, p + 4).equals("traf")) continue;
        int id = moof.getInt(find(moof, p, "tfhd") + 12), run = find(moof, p, "trun");
        int n = moof.getInt(run + 12);
        if (id < 1 || id > tracks.length || n < 0 || run + 20 + 12L * n > size) return false;
        Track t = tracks[id - 1];
        if (pass == 1) {
          // A gap between fragments belongs to the sample before it.
          long gap = moof.getLong(find(moof, p, "tfdt") + 12) - t.written;
          if (gap > 0 && t.duration.n > 0) {
            t.duration.a[t.duration.n - 1] += gap;
            t.written += gap;
          }
          t.chunk(end + moof.getInt(run + 16), n);
        }
        for (int i = 0, q = run + 20; i < n; i++, q += 12) {
          if (pass == 0) used += moof.getInt(q + 4);
          else t.sample(moof.getInt(q + 4), moof.getInt(q), moof.getInt(q + 8) == KEY);
        }
      }
      if (used != media) return false;
    }
    end += size + 8 + media;
    return true;
  }

  private static ByteBuffer read(FileChannel in, long at, int count) throws IOException {
    ByteBuffer b = ByteBuffer.allocate(count);
    while (b.hasRemaining()) {
      int n = in.read(b, at + b.position());
      if (n < 0) throw new IOException("Berkas terpotong");
    }
    return b;
  }

  private static String type(ByteBuffer b, int at) {
    return new String(b.array(), at, 4, java.nio.charset.StandardCharsets.ISO_8859_1);
  }

  private static byte[] slice(ByteBuffer b, int at, int count) {
    return Arrays.copyOfRange(b.array(), at, at + count);
  }

  private static int find(ByteBuffer b, int parent, String type) throws IOException {
    int stop = parent + b.getInt(parent);
    for (int p = parent + 8; p + 8 <= stop && b.getInt(p) >= 8; p += b.getInt(p))
      if (type(b, p + 4).equals(type)) return p;
    throw new IOException("Kotak " + type + " tidak ada");
  }

  // ---- Boxes ----

  private void moov(Out o, boolean fragmented) {
    long longest = 0;
    for (Track t : tracks) longest = Math.max(longest, t.written * 1000 / t.scale);
    int moov = o.open("moov");
    int box = o.open("mvhd", 1, 0);
    o.u64(created).u64(created).u32(1000).u64(longest).u32(0x10000).u16(0x100).zero(10);
    o.bytes(matrix(0, 0, 0)).zero(24).u32(3);
    o.close(box);
    for (Track t : tracks) if (fragmented || t.size.n > 0) trak(o, t);
    if (fragmented) {
      int mvex = o.open("mvex");
      for (Track t : tracks) {
        box = o.open("trex", 0, 0);
        o.u32(t.id).u32(1).u32(0).u32(0).u32(0);
        o.close(box);
      }
      o.close(mvex);
    }
    o.close(moov);
  }

  private void trak(Out o, Track t) {
    int trak = o.open("trak");
    int box = o.open("tkhd", 1, 3);
    o.u64(created).u64(created).u32(t.id).u32(0).u64(t.written * 1000 / t.scale).zero(12);
    o.u16(t.video ? 0 : 0x100).u16(0).bytes(t.matrix);
    o.u32((long) t.width << 16).u32((long) t.height << 16);
    o.close(box);
    int mdia = o.open("mdia");
    box = o.open("mdhd", 1, 0);
    o.u64(created).u64(created).u32(t.scale).u64(t.written).u16(0x55c4).u16(0);
    o.close(box);
    box = o.open("hdlr", 0, 0);
    o.u32(0).tag(t.video ? "vide" : "soun").zero(13);
    o.close(box);
    int minf = o.open("minf");
    box = t.video ? o.open("vmhd", 0, 1) : o.open("smhd", 0, 0);
    o.zero(t.video ? 8 : 4);
    o.close(box);
    int dinf = o.open("dinf");
    int dref = o.open("dref", 0, 0);
    o.u32(1);
    o.close(o.open("url ", 0, 1));
    o.close(dref);
    o.close(dinf);
    int stbl = o.open("stbl");
    o.bytes(t.stsd);
    runs(o, "stts", t.duration, false);
    if (t.keys.n > 0) {
      box = o.open("stss", 0, 0);
      o.u32(t.keys.n);
      for (int i = 0; i < t.keys.n; i++) o.u32(t.keys.a[i]);
      o.close(box);
    }
    runs(o, "stsc", t.perChunk, true);
    box = o.open("stsz", 0, 0);
    o.u32(0).u32(t.size.n);
    for (int i = 0; i < t.size.n; i++) o.u32(t.size.a[i]);
    o.close(box);
    box = o.open("co64", 0, 0);
    o.u32(t.perChunk.n);
    for (int i = 0; i < t.perChunk.n; i++) o.u64(t.chunks[i]);
    o.close(box);
    o.close(stbl);
    o.close(minf);
    o.close(mdia);
    o.close(trak);
  }

  /** Run-length tables: stts holds (count, value), stsc holds (first chunk, value, 1). */
  private static void runs(Out o, String type, Ints v, boolean chunks) {
    int box = o.open(type, 0, 0), total = 0, count = o.n;
    o.u32(0);
    for (int i = 0, j; i < v.n; i = j) {
      for (j = i + 1; j < v.n && v.a[j] == v.a[i]; ) j++;
      if (chunks) o.u32(i + 1).u32(v.a[i]).u32(1);
      else o.u32(j - i).u32(v.a[i]);
      total++;
    }
    o.set(count, total);
    o.close(box);
  }

  private static byte[] matrix(int rotation, int w, int h) {
    int one = 0x10000;
    int[] m =
        rotation == 90
            ? new int[] {0, one, 0, -one, 0, 0, h << 16, 0}
            : rotation == 180
                ? new int[] {-one, 0, 0, 0, -one, 0, w << 16, h << 16}
                : rotation == 270
                    ? new int[] {0, -one, 0, one, 0, 0, 0, w << 16}
                    : new int[] {one, 0, 0, 0, one, 0, 0, 0};
    Out o = new Out();
    for (int v : m) o.u32(v);
    return Arrays.copyOf(o.u32(0x40000000).b, 36);
  }

  private static byte[] avc(int w, int h, byte[] sps, byte[] pps) {
    Out o = new Out();
    int stsd = o.open("stsd", 0, 0);
    o.u32(1);
    int entry = o.open("avc1");
    o.zero(6).u16(1).zero(16).u16(w).u16(h).u32(0x480000).u32(0x480000).u32(0).u16(1).zero(32);
    o.u16(24).u16(0xffff);
    int box = o.open("avcC");
    o.u8(1).u8(sps[1]).u8(sps[2]).u8(sps[3]).u8(0xff).u8(0xe1).u16(sps.length).bytes(sps);
    o.u8(1).u16(pps.length).bytes(pps);
    o.close(box);
    o.close(entry);
    o.close(stsd);
    return Arrays.copyOf(o.b, o.n);
  }

  /** AAC-LC mono. */
  private static byte[] aac(int rate) {
    int[] rates = {96000, 88200, 64000, 48000, 44100, 32000, 24000, 22050, 16000, 12000, 11025, 8000};
    int index = 0;
    while (rates[index] != rate) index++;
    Out o = new Out();
    int stsd = o.open("stsd", 0, 0);
    o.u32(1);
    int entry = o.open("mp4a");
    o.zero(6).u16(1).zero(8).u16(1).u16(16).u32(0).u32((long) rate << 16);
    int box = o.open("esds", 0, 0);
    o.u8(3).u8(25).u16(0).u8(0).u8(4).u8(17).u8(0x40).u8(0x15).zero(3).u32(0).u32(0);
    o.u8(5).u8(2).u16(2 << 11 | index << 7 | 1 << 3).u8(6).u8(1).u8(2);
    o.close(box);
    o.close(entry);
    o.close(stsd);
    return Arrays.copyOf(o.b, o.n);
  }

  // ---- H.264 start codes ----

  private static boolean startsAt(byte[] d, int i) {
    return i >= 0 && i + 2 < d.length && d[i] == 0 && d[i + 1] == 0 && d[i + 2] == 1;
  }

  /** Position just after the next start code, or the end of the data. */
  private static int next(byte[] d, int from) {
    for (int i = from; i + 2 < d.length; i++) if (startsAt(d, i)) return i + 3;
    return d.length;
  }

  private static byte[] strip(byte[] d) {
    int from = next(d, 0);
    return from == d.length ? d : Arrays.copyOfRange(d, from, d.length);
  }
}
