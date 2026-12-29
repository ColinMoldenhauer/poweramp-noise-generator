package at.colin.noise;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.media.ExifInterface;
import android.net.Uri;
import android.view.View;
import android.view.ViewOutlineProvider;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Random;

/** Cover art of a noise: background colour or image, plus an optional waveform. */
final class Cover {
    static final int SIZE = 600;
    static final String NONE = "none";
    static final String RANDOM = "random:";
    static final String VOICE = "voice";

    private static final String[] NAMES =
            {"white", "pink", "brown", "blue", "violet", "grey", "green", "custom"};
    private static final int[] BACKGROUNDS = {0xFFECEFF4, 0xFFE8799C, 0xFF6F4E37, 0xFF4272C4,
            0xFF7A58A8, 0xFF80868F, 0xFF4C8C66, 0xFF232936};
    private static final int[] TRACES = {0xFF232936, 0xFFFFF5F8, 0xFFF4E2CB, 0xFFEEF4FF,
            0xFFF5EEFF, 0xFFF8F9FB, 0xFFECFAF1, 0xFFFFFFFF};

    private static Map<String, float[]> presets;

    /** Rounds the corners of a view showing a cover; only for display, not the art itself. */
    static void roundCorners(View view) {
        view.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline outline) {
                outline.setRoundRect(0, 0, v.getWidth(), v.getHeight(), v.getWidth() * 0.18f);
            }
        });
        view.setClipToOutline(true);
    }

    /** Name of the built-in look that belongs to a noise. */
    static String defaultName(Track t) {
        return t.custom ? "custom" : t.id;
    }

    private static int look(Track t) {
        for (int i = 0; i < NAMES.length; i++) if (NAMES[i].equals(defaultName(t))) return i;
        return NAMES.length - 1;
    }

    /** Waveform presets by name, in file order. */
    static synchronized Map<String, float[]> presets(Context context) {
        if (presets == null) {
            Map<String, float[]> read = new LinkedHashMap<>();
            try (BufferedReader in = new BufferedReader(
                    new InputStreamReader(context.getAssets().open("traces.txt")))) {
                for (String line; (line = in.readLine()) != null; ) {
                    String[] parts = line.split(" ");
                    float[] values = new float[parts.length - 1];
                    for (int i = 0; i < values.length; i++) values[i] = Float.parseFloat(parts[i + 1]);
                    read.put(parts[0], values);
                }
            } catch (IOException e) {
                android.util.Log.e("Noise", "cannot read waveforms", e);
            }
            presets = read;
        }
        return presets;
    }

    static int background(Context context, Track t) {
        return Track.prefs(context).getInt("cover_bg" + t.key, BACKGROUNDS[look(t)]);
    }

    /** Preset name, NONE, RANDOM + seed, or null for the default. */
    static String waveform(Context context, Track t) {
        return Track.prefs(context).getString("cover_wave" + t.key, null);
    }

    static File image(Context context, Track t) {
        return new File(context.getFilesDir(), "cover-" + t.id + ".jpg");
    }

    static boolean customised(Context context, Track t) {
        SharedPreferences prefs = Track.prefs(context);
        return prefs.contains("cover_bg" + t.key) || prefs.contains("cover_wave" + t.key)
                || image(context, t).exists();
    }

    static void setBackground(Context context, Track t, int colour) {
        image(context, t).delete();               // a colour replaces an image
        Track.save(Track.prefs(context).edit().putInt("cover_bg" + t.key, colour));
    }

    static void setWaveform(Context context, Track t, String waveform) {
        SharedPreferences.Editor edit = Track.prefs(context).edit();
        if (waveform == null) edit.remove("cover_wave" + t.key);
        else edit.putString("cover_wave" + t.key, waveform);
        Track.save(edit);
    }

    static void removeImage(Context context, Track t) {
        image(context, t).delete();
        Track.save(Track.prefs(context).edit());
    }

    static void reset(Context context, Track t) {
        image(context, t).delete();
        Track.save(Track.prefs(context).edit().remove("cover_bg" + t.key).remove("cover_wave" + t.key).remove("cover_voice" + t.key));
    }

    /** Stores a centre crop of the picked picture as the background. */
    static void setImage(Context context, Track t, Uri uri) throws IOException {
        File temp = File.createTempFile("pick", null, context.getCacheDir());
        try {
            try (InputStream in = context.getContentResolver().openInputStream(uri);
                 OutputStream out = new FileOutputStream(temp)) {
                byte[] buffer = new byte[65536];
                for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
            }
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(temp.getPath(), options);
            int shortSide = Math.min(options.outWidth, options.outHeight);
            options.inSampleSize = 1;
            while (shortSide / (options.inSampleSize * 2) >= SIZE) options.inSampleSize *= 2;
            options.inJustDecodeBounds = false;
            Bitmap source = BitmapFactory.decodeFile(temp.getPath(), options);
            if (source == null) throw new IOException("not a readable image");

            int side = Math.min(source.getWidth(), source.getHeight());
            int left = (source.getWidth() - side) / 2, top = (source.getHeight() - side) / 2;
            Bitmap square = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(square);
            // phone photos are often stored sideways, with the rotation noted in EXIF
            int orientation = new ExifInterface(temp.getPath())
                    .getAttributeInt(ExifInterface.TAG_ORIENTATION, 1);
            if (orientation == 6) canvas.rotate(90, SIZE / 2f, SIZE / 2f);
            if (orientation == 3) canvas.rotate(180, SIZE / 2f, SIZE / 2f);
            if (orientation == 8) canvas.rotate(270, SIZE / 2f, SIZE / 2f);
            canvas.drawBitmap(source, new Rect(left, top, left + side, top + side),
                    new Rect(0, 0, SIZE, SIZE), new Paint(Paint.FILTER_BITMAP_FLAG));
            try (OutputStream out = new FileOutputStream(image(context, t))) {
                square.compress(Bitmap.CompressFormat.JPEG, 90, out);
            }
            Track.save(Track.prefs(context).edit());
        } finally {
            temp.delete();
        }
    }

    static Bitmap render(Context context, Track t, int size) {
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.scale(size / (float) SIZE, size / (float) SIZE);

        Bitmap picture = image(context, t).exists()
                ? BitmapFactory.decodeFile(image(context, t).getPath()) : null;
        int background = background(context, t);
        if (picture != null) {
            canvas.drawBitmap(picture, null, new Rect(0, 0, SIZE, SIZE), new Paint(Paint.FILTER_BITMAP_FLAG));
        } else {
            canvas.drawColor(background);
        }

        String waveform = waveform(context, t);
        if (NONE.equals(waveform)) return bitmap;
        float[] values;
        if (VOICE.equals(waveform)) {
            values = voice(context, t);
        } else if (waveform != null && waveform.startsWith(RANDOM)) {
            values = random(Long.parseLong(waveform.substring(RANDOM.length())));
        } else {
            values = presets(context).get(waveform != null ? waveform : defaultName(t));
        }
        if (values == null) return bitmap;

        Path path = new Path();
        for (int i = 0; i < values.length; i++) {
            float x = 60 + (SIZE - 120f) * i / (values.length - 1);
            float y = SIZE / 2f + 170 * values[i];
            if (i == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeCap(Paint.Cap.ROUND);
        if (picture != null) {                    // dark outline keeps it visible on any picture
            paint.setStrokeWidth(11);
            paint.setColor(0x99000000);
            canvas.drawPath(path, paint);
            paint.setColor(0xFFFFFFFF);
        } else if (background == BACKGROUNDS[look(t)]) {
            paint.setColor(TRACES[look(t)]);
        } else {                                  // dark on light colours, white on dark ones
            double luminance = 0.299 * ((background >> 16) & 255)
                    + 0.587 * ((background >> 8) & 255) + 0.114 * (background & 255);
            paint.setColor(luminance > 160 ? 0xFF232936 : 0xFFFFFFFF);
        }
        paint.setStrokeWidth(5);
        canvas.drawPath(path, paint);
        return bitmap;
    }

    /** The recorded outline, or null if nothing was recorded. */
    static float[] voice(Context context, Track t) {
        String stored = Track.prefs(context).getString("cover_voice" + t.key, null);
        if (stored == null) return null;
        String[] parts = stored.split(" ");
        float[] values = new float[parts.length];
        for (int i = 0; i < parts.length; i++) values[i] = Float.parseFloat(parts[i]);
        return values;
    }

    /**
     * Reduces a recording to its outline (alternating maxima and minima), with silence trimmed,
     * and uses it as the waveform. Only the outline is stored, not the audio.
     *
     * @return false if the recording was (nearly) silent
     */
    static boolean setVoice(Context context, Track t, short[] audio, int length) {
        int peak = 0;
        for (int i = 0; i < length; i++) peak = Math.max(peak, Math.abs(audio[i]));
        if (peak < 1000) return false;
        int from = 0, to = length;
        while (Math.abs(audio[from]) < peak / 20) from++;
        while (Math.abs(audio[to - 1]) < peak / 20) to--;
        int bins = 110;
        if (to - from < bins) return false;

        StringBuilder values = new StringBuilder();
        for (int b = 0; b < bins; b++) {
            int start = from + (int) ((long) (to - from) * b / bins);
            int end = from + (int) ((long) (to - from) * (b + 1) / bins);
            int max = audio[start], min = audio[start];
            for (int i = start; i < end; i++) {
                max = Math.max(max, audio[i]);
                min = Math.min(min, audio[i]);
            }
            values.append(max / (float) peak).append(' ').append(min / (float) peak).append(' ');
        }
        Track.save(Track.prefs(context).edit()
                .putString("cover_voice" + t.key, values.toString().trim())
                .putString("cover_wave" + t.key, VOICE));
        return true;
    }

    /** A random trace, anywhere between jagged and smooth. */
    private static float[] random(long seed) {
        Random random = new Random(seed);
        double smoothing = 0.95 * random.nextDouble();
        float[] values = new float[220];
        double value = 0, peak = 1e-9;
        for (int i = 0; i < values.length; i++) {
            value = smoothing * value + (1 - smoothing) * random.nextGaussian();
            values[i] = (float) value;
            peak = Math.max(peak, Math.abs(value));
        }
        for (int i = 0; i < values.length; i++) values[i] /= (float) peak;
        return values;
    }
}
