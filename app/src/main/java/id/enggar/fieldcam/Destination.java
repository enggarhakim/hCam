package id.enggar.fieldcam;

import android.content.*;
import android.net.Uri;
import android.provider.DocumentsContract;
import java.io.IOException;

// A null tree means the original MediaStore destination. Never redirect a failed write.
final class Destination {
  static final int RW =
      Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;

  static Uri load(Context c) {
    String value = c.getSharedPreferences(Capture.PREFS, 0).getString("tree", null);
    return value == null ? null : Uri.parse(value);
  }

  static boolean internal(Uri tree) {
    return tree == null
        || (DocumentsContract.isTreeUri(tree)
            && "com.android.externalstorage.documents".equals(tree.getAuthority())
            && Policy.internal(DocumentsContract.getTreeDocumentId(tree)));
  }

  static boolean allowed(Context c, Uri tree) {
    if (tree == null) return true;
    for (UriPermission p : c.getContentResolver().getPersistedUriPermissions())
      if (tree.equals(p.getUri()) && p.isWritePermission() && p.isReadPermission()) return true;
    return false;
  }

  static void choose(Context c, Uri tree) {
    Uri old = load(c);
    ContentResolver resolver = c.getContentResolver();
    if (tree != null) {
      if (!internal(tree)) throw new IllegalArgumentException("Pilih subfolder internal.");
      resolver.takePersistableUriPermission(tree, RW);
      if (!allowed(c, tree)) throw new SecurityException();
    }
    if (java.util.Objects.equals(old, tree)) return;
    c.getSharedPreferences(Capture.PREFS, 0)
        .edit()
        .putString("tree", tree == null ? null : tree.toString())
        .remove("latest")
        .apply();
    Capture.latest = null;
    if (old != null)
      try {
        resolver.releasePersistableUriPermission(old, RW);
      } catch (SecurityException ignored) {
      }
  }

  static String label(Uri tree) {
    if (tree == null) return "Internal / Movies/FieldCam";
    String id = DocumentsContract.getTreeDocumentId(tree);
    return id.startsWith("primary:") ? "Internal / " + id.substring(8) : id.replace(":", " / ");
  }

  static Uri create(ContentResolver r, Uri tree, String name) throws IOException {
    Uri parent =
        DocumentsContract.buildDocumentUriUsingTree(
            tree, DocumentsContract.getTreeDocumentId(tree));
    Uri u = DocumentsContract.createDocument(r, parent, "video/mp4", name);
    if (u == null) throw new IOException("Folder tidak dapat ditulis");
    return u;
  }
}
