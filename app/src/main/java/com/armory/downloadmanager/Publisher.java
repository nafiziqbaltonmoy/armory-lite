package com.armory.downloadmanager;

import android.Manifest;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.webkit.MimeTypeMap;

import com.armory.downloadmanager.core.FatalException;
import com.armory.downloadmanager.core.Names;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Moves a finished file into the public Download/Armory folder. */
final class Publisher {
    private Publisher() {}

    private static final String APK = "application/vnd.android.package-archive";
    // Endings of web scripts, which say nothing about the file they sent.
    private static final List<String> SCRIPTS =
            Arrays.asList("php", "asp", "aspx", "jsp", "cgi", "bin", "do", "ashx");

    private static boolean specific(String type) {
        return type != null && !type.isEmpty() && !type.equals("application/octet-stream")
                && !type.equals("binary/octet-stream") && !type.equals("application/force-download")
                && !type.equals("application/download") && type.indexOf('/') > 0;
    }

    private static String knownType(String ext) {
        if (ext.equals("apk")) return APK;
        if (ext.equals("ts")) return "video/mp2t";
        if (ext.equals("mkv")) return "video/x-matroska";
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
    }

    /** The type used to open a saved file, "*&#47;*" if nothing is known about it. */
    static String openType(String name, String serverType) {
        String known = knownType(Names.extension(name));
        if (known != null) return known;
        return specific(serverType) ? serverType.toLowerCase(Locale.ROOT) : "*/*";
    }

    /** Reads the start of a stream. */
    static String sniff(InputStream in) throws IOException {
        byte[] head = new byte[4096];
        int length = 0;
        int n;
        while (length < head.length && (n = in.read(head, length, head.length - length)) >= 0) length += n;
        return Names.sniff(head, length);
    }

    /** Gives a file the right ending when the link did not, so that other apps can open it. */
    static String fixName(File file, String name, String serverType) {
        String ext = Names.extension(name);
        if (!ext.isEmpty() && !ext.matches("[0-9]+") && !SCRIPTS.contains(ext)) return name;
        String found = "";
        try (InputStream in = new FileInputStream(file)) {
            found = sniff(in);
        } catch (IOException ignored) {
            // publishing will report a file that cannot be read
        }
        if (found.isEmpty() && specific(serverType)) {
            String guess = MimeTypeMap.getSingleton().getExtensionFromMimeType(serverType);
            if (guess != null) found = guess;
        }
        return found.isEmpty() || found.equals(ext) ? name : Names.clean(name + "." + found);
    }

    /** Returns an address for the saved file: a content address on Android 10 and up, else a file address. */
    static String publish(Context context, File file, String name) throws FatalException {
        return Build.VERSION.SDK_INT >= 29 ? publishToStore(context, file, name)
                : publishToFolder(context, file, name);
    }

    private static String publishToStore(Context context, File file, String name) throws FatalException {
        ContentResolver resolver = context.getContentResolver();
        String type = knownType(Names.extension(name));
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
        // A type that matches the extension stops Android renaming the file.
        values.put(MediaStore.MediaColumns.MIME_TYPE, type != null ? type : "application/octet-stream");
        values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Armory");
        values.put(MediaStore.MediaColumns.IS_PENDING, 1);
        Uri uri = null;
        try {
            uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
            if (uri == null) throw new IllegalStateException("storage refused the file");
            try (OutputStream out = resolver.openOutputStream(uri); InputStream in = new FileInputStream(file)) {
                if (out == null) throw new IllegalStateException("storage is not available");
                copy(in, out);
            }
            ContentValues done = new ContentValues();
            done.put(MediaStore.MediaColumns.IS_PENDING, 0);
            resolver.update(uri, done, null, null);
            return uri.toString();
        } catch (Exception e) {
            if (uri != null) resolver.delete(uri, null, null);
            throw new FatalException("Could not save to Downloads. Check free storage. " + e.getMessage());
        }
    }

    /** Android 9 and older: the shared Download folder is written to directly. */
    @SuppressWarnings("deprecation")
    private static String publishToFolder(Context context, File file, String name) throws FatalException {
        if (Build.VERSION.SDK_INT >= 23 && context.checkSelfPermission(
                Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            throw new FatalException("Allow Storage access for Armory, then tap Retry");
        }
        File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Armory");
        if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) {
            throw new FatalException("Could not create the Download/Armory folder. Check that storage is available.");
        }
        File target = unique(dir, name);
        try {
            // Same storage: moving is instant and needs no extra space.
            if (!file.renameTo(target)) {
                try (InputStream in = new FileInputStream(file); OutputStream out = new FileOutputStream(target)) {
                    copy(in, out);
                }
            }
        } catch (IOException e) {
            target.delete();
            throw new FatalException("Could not save to Downloads. Check free storage. " + e.getMessage());
        }
        String type = knownType(Names.extension(target.getName()));
        MediaScannerConnection.scanFile(context, new String[] {target.getAbsolutePath()},
                new String[] {type}, null);
        return Uri.fromFile(target).toString();
    }

    private static File unique(File dir, String name) {
        File target = new File(dir, name);
        if (!target.exists()) return target;
        int dot = name.lastIndexOf('.');
        String stem = dot > 0 ? name.substring(0, dot) : name;
        String ext = dot > 0 ? name.substring(dot) : "";
        for (int i = 1; i < 1000; i++) {
            target = new File(dir, stem + " (" + i + ")" + ext);
            if (!target.exists()) return target;
        }
        return new File(dir, stem + "-" + System.currentTimeMillis() + ext);
    }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buffer = new byte[64 * 1024];
        int n;
        while ((n = in.read(buffer)) >= 0) out.write(buffer, 0, n);
    }

    /**
     * Other apps cannot be given file addresses on Android 7 and up. Returns an address they can
     * read, or null if the saved file is not known to the media database yet.
     */
    static Uri shareable(Context context, Uri uri) {
        if (!"file".equals(uri.getScheme()) || Build.VERSION.SDK_INT < 24) return uri;
        Uri files = MediaStore.Files.getContentUri("external");
        try (Cursor c = context.getContentResolver().query(files,
                new String[] {MediaStore.Files.FileColumns._ID},
                MediaStore.Files.FileColumns.DATA + "=?", new String[] {String.valueOf(uri.getPath())}, null)) {
            if (c != null && c.moveToFirst()) return ContentUris.withAppendedId(files, c.getLong(0));
        } catch (RuntimeException ignored) {
            // no access to the media database
        }
        return null;
    }

    /** Deletes a file saved by publish. */
    static void delete(Context context, String saved) {
        Uri uri = Uri.parse(saved);
        try {
            if ("file".equals(uri.getScheme())) {
                File f = new File(String.valueOf(uri.getPath()));
                if (f.delete()) {
                    MediaScannerConnection.scanFile(context, new String[] {f.getAbsolutePath()}, null, null);
                }
            } else {
                context.getContentResolver().delete(uri, null, null);
            }
        } catch (RuntimeException ignored) {
            // already removed by another app
        }
    }
}
