package at.colin.noise;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.graphics.Point;
import android.database.MatrixCursor;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.ParcelFileDescriptor;
import android.os.ProxyFileDescriptorCallback;
import android.os.storage.StorageManager;
import android.provider.DocumentsContract.Document;
import android.provider.DocumentsContract.Root;
import android.provider.DocumentsProvider;
import android.util.Log;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.OutputStream;

public class NoiseProvider extends DocumentsProvider {
    private static final String ROOT = "root";
    private static final String[] FILES = {"white.wav", "pink.wav", "brown.wav"};
    private static final String[] TITLES = {"White noise", "Pink noise", "Brown noise"};
    static final String PREFS = "settings";
    static final String KEY_SECONDS = "seconds";
    static final String KEY_ENABLED = "enabled";
    static final String KEY_CHANGED = "changed";
    private static final String[] ROOT_COLUMNS = {
            Root.COLUMN_ROOT_ID, Root.COLUMN_DOCUMENT_ID, Root.COLUMN_TITLE,
            Root.COLUMN_ICON, Root.COLUMN_FLAGS
    };
    // title, duration etc. are MediaStore names; track_wave is Poweramp's
    private static final String[] COLUMNS = {
            Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE, Document.COLUMN_FLAGS, Document.COLUMN_LAST_MODIFIED,
            "title", "duration", "artist", "album", "track", "track_wave"
    };

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor queryRoots(String[] projection) {
        MatrixCursor c = new MatrixCursor(projection != null ? projection : ROOT_COLUMNS);
        MatrixCursor.RowBuilder r = c.newRow();
        r.add(Root.COLUMN_ROOT_ID, ROOT);
        r.add(Root.COLUMN_DOCUMENT_ID, ROOT);
        r.add(Root.COLUMN_TITLE, "Noise generator");
        r.add(Root.COLUMN_ICON, R.mipmap.ic_launcher);
        r.add(Root.COLUMN_FLAGS, Root.FLAG_LOCAL_ONLY | Root.FLAG_SUPPORTS_IS_CHILD);
        return c;
    }

    @Override
    public Cursor queryDocument(String documentId, String[] projection) throws FileNotFoundException {
        MatrixCursor c = new MatrixCursor(projection != null ? projection : COLUMNS);
        if (ROOT.equals(documentId)) {
            MatrixCursor.RowBuilder r = c.newRow();
            r.add(Document.COLUMN_DOCUMENT_ID, ROOT);
            r.add(Document.COLUMN_DISPLAY_NAME, "Noise");
            r.add(Document.COLUMN_MIME_TYPE, Document.MIME_TYPE_DIR);
            r.add(Document.COLUMN_FLAGS, 0);
            r.add(Document.COLUMN_LAST_MODIFIED, modified());
        } else {
            addTrack(c, color(documentId));
        }
        return c;
    }

    @Override
    public Cursor queryChildDocuments(String parent, String[] projection, String sortOrder) {
        MatrixCursor c = new MatrixCursor(projection != null ? projection : COLUMNS);
        if (ROOT.equals(parent)) {
            for (int i = 0; i < FILES.length; i++) {
                if (enabled(getContext(), i)) addTrack(c, i);
            }
        }
        return c;
    }

    @Override
    public boolean isChildDocument(String parent, String documentId) {
        if (!ROOT.equals(parent)) return false;
        for (String f : FILES) if (f.equals(documentId)) return true;
        return false;
    }

    static boolean enabled(Context context, int color) {
        return context.getSharedPreferences(PREFS, 0).getBoolean(KEY_ENABLED + color, true);
    }

    static int seconds(Context context, int color) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, 0);
        // KEY_SECONDS alone is the single length stored by version 1.5
        int fallback = prefs.getInt(KEY_SECONDS, Noise.DEFAULT_SECONDS);
        return Math.min(prefs.getInt(KEY_SECONDS + color, fallback), Noise.MAX_SECONDS);
    }

    /** Changes on app updates and length changes, so that a rescan updates the tracks. */
    private long modified() {
        long updated = 0;
        try {
            updated = getContext().getPackageManager()
                    .getPackageInfo(getContext().getPackageName(), 0).lastUpdateTime;
        } catch (PackageManager.NameNotFoundException ignored) {
            // cannot happen for our own package
        }
        return Math.max(updated, getContext().getSharedPreferences(PREFS, 0).getLong(KEY_CHANGED, 0));
    }

    private void addTrack(MatrixCursor c, int i) {
        int seconds = seconds(getContext(), i);
        MatrixCursor.RowBuilder r = c.newRow();
        r.add(Document.COLUMN_DOCUMENT_ID, FILES[i]);
        r.add(Document.COLUMN_DISPLAY_NAME, TITLES[i] + ".wav");   // shown if Poweramp lists file names
        r.add(Document.COLUMN_MIME_TYPE, "audio/x-wav");
        // an endless track gets a nominal size, as in Poweramp's example for streams
        r.add(Document.COLUMN_SIZE, Noise.size(seconds > 0 ? seconds : Noise.MAX_SECONDS));
        r.add(Document.COLUMN_FLAGS, Document.FLAG_SUPPORTS_THUMBNAIL);
        r.add(Document.COLUMN_LAST_MODIFIED, modified());
        r.add("title", TITLES[i]);
        r.add("duration", seconds * 1000L);   // 0 = endless stream
        r.add("artist", "Noise generator");
        r.add("album", "Noise");
        r.add("track", i + 1);
        r.add("track_wave", new byte[0]);   // empty = don't read the whole file to draw a waveform
    }

    private static int track(String documentId) throws FileNotFoundException {
        for (int i = 0; i < FILES.length; i++) if (FILES[i].equals(documentId)) return i;
        throw new FileNotFoundException(documentId);
    }

    /** A pipe fed by a thread, which ends as soon as the reader closes the other end. */
    private static ParcelFileDescriptor openStream(final int color) throws FileNotFoundException {
        try {
            final ParcelFileDescriptor[] pipe = ParcelFileDescriptor.createPipe();
            new Thread("noise-stream") {
                @Override
                public void run() {
                    try (OutputStream out = new ParcelFileDescriptor.AutoCloseOutputStream(pipe[1])) {
                        Noise.stream(color, out);
                    } catch (IOException closedByReader) {
                        // normal end of playback
                    }
                }
            }.start();
            return pipe[0];
        } catch (IOException e) {
            throw new FileNotFoundException(e.toString());
        }
    }

    @Override
    public AssetFileDescriptor openDocumentThumbnail(String documentId, Point sizeHint,
            CancellationSignal signal) throws FileNotFoundException {
        // white.wav -> assets/white.png
        String art = FILES[track(documentId)].replace(".wav", ".png");
        try {
            return getContext().getAssets().openFd(art);
        } catch (IOException e) {
            throw new FileNotFoundException(e.toString());
        }
    }

    private static int color(String documentId) throws FileNotFoundException {
        for (int i = 0; i < FILES.length; i++) if (FILES[i].equals(documentId)) return i;
        throw new FileNotFoundException(documentId);
    }

    @Override
    public ParcelFileDescriptor openDocument(String documentId, String mode, CancellationSignal signal)
            throws FileNotFoundException {
        if (!"r".equals(mode)) throw new FileNotFoundException("read only");
        final int color = track(documentId);
        final int seconds = seconds(getContext(), color);
        if (seconds == 0) return openStream(color);
        final long size = Noise.size(seconds);   // stays fixed while this file is open
        final HandlerThread thread = new HandlerThread("noise");
        thread.start();
        try {
            ProxyFileDescriptorCallback callback = new ProxyFileDescriptorCallback() {
                @Override
                public long onGetSize() {
                    return size;
                }

                @Override
                public int onRead(long offset, int length, byte[] data) {
                    return Noise.read(color, size, offset, length, data);
                }

                @Override
                public void onRelease() {
                    thread.quitSafely();
                }
            };
            // Android 8+ API, called reflectively so that it compiles against an older android.jar
            StorageManager storage = (StorageManager) getContext().getSystemService("storage");
            return (ParcelFileDescriptor) StorageManager.class
                    .getMethod("openProxyFileDescriptor", int.class,
                            ProxyFileDescriptorCallback.class, Handler.class)
                    .invoke(storage, ParcelFileDescriptor.MODE_READ_ONLY, callback,
                            new Handler(thread.getLooper()));
        } catch (Exception e) {
            thread.quit();
            Log.e("NoiseProvider", "open failed", e);
            throw new FileNotFoundException(e.toString());
        }
    }
}
