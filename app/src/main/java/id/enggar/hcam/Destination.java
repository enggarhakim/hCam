package id.enggar.hcam;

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
    if (tree == null) return "Movies/hCam";
    String id = DocumentsContract.getTreeDocumentId(tree);
    return id.startsWith("primary:") ? id.substring(8) : id.replace(":", " / ");
  }

  static String path(Context c, Uri u) {
    try {
      if (DocumentsContract.isDocumentUri(c, u))
        return android.os.Environment.getExternalStorageDirectory()
            + "/"
            + DocumentsContract.getDocumentId(u).substring(8);
      try (android.database.Cursor q =
          c.getContentResolver().query(u, new String[] {"_data"}, null, null, null)) {
        return q != null && q.moveToFirst() ? q.getString(0) : null;
      }
    } catch (Exception e) {
      return null;
    }
  }

  static void delete(Context c, Uri u) {
    try {
      if (DocumentsContract.isDocumentUri(c, u))
        DocumentsContract.deleteDocument(c.getContentResolver(), u);
      else c.getContentResolver().delete(u, null, null);
    } catch (Exception ignored) {
    }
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
