package at.colin.noise;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Locale;

public class MainActivity extends Activity {
    private static final String[] NAMES = {"White noise", "Pink noise", "Brown noise"};

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(48, 48, 48, 48);

        section(layout, "Tracks", "Tick the colours to show in Poweramp and tap a length to "
                + "change it. Changes are saved at once; rescan in Poweramp afterwards.");
        for (int color = 0; color < NAMES.length; color++) addRow(layout, color);

        section(layout, "Endless or fixed length",
                "An endless track plays until you stop it, without seeking. With a fixed length, "
                + "a track behaves like a file: you can seek, and Poweramp moves on when it ends.");
        section(layout, "Setup in Poweramp",
                "Settings > Library > Music Folders > Add Folder or Storage, then pick "
                + "\"Noise generator\" in the side menu and tap \"Use this folder\".");

        // scrolls on small screens and in landscape
        ScrollView scroll = new ScrollView(this);
        scroll.addView(layout);
        setContentView(scroll);
    }

    /** Checkbox for showing the colour, and a button showing its length. */
    private void addRow(LinearLayout layout, final int color) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);

        CheckBox box = new CheckBox(this);
        box.setText(NAMES[color]);
        box.setTextSize(18);
        box.setChecked(NoiseProvider.enabled(this, color));
        row.addView(box, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));

        final Button length = new Button(this);
        length.setText(label(NoiseProvider.seconds(this, color)));
        length.setEnabled(box.isChecked());
        length.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                chooseLength(color, length);
            }
        });
        row.addView(length);

        box.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton v, boolean checked) {
                length.setEnabled(checked);
                save(edit().putBoolean(NoiseProvider.KEY_ENABLED + color, checked));
            }
        });
        layout.addView(row);
    }

    private void chooseLength(final int color, final Button button) {
        int current = NoiseProvider.seconds(this, color);
        LinearLayout wheels = new LinearLayout(this);
        wheels.setGravity(Gravity.CENTER);
        final NumberPicker hours = picker(wheels, "h", Noise.MAX_SECONDS / 3600, current / 3600);
        final NumberPicker minutes = picker(wheels, "min", 59, current / 60 % 60);
        final NumberPicker seconds = picker(wheels, "s", 59, current % 60);

        new AlertDialog.Builder(this)
                .setTitle(NAMES[color] + " (all zero = endless)")
                .setView(wheels)
                .setPositiveButton("OK", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        // commits a value that was typed but not yet confirmed
                        hours.clearFocus();
                        minutes.clearFocus();
                        seconds.clearFocus();
                        int total = Math.min(Noise.MAX_SECONDS, hours.getValue() * 3600
                                + minutes.getValue() * 60 + seconds.getValue());
                        button.setText(label(total));
                        save(edit().putInt(NoiseProvider.KEY_SECONDS + color, total));
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private SharedPreferences.Editor edit() {
        return getSharedPreferences(NoiseProvider.PREFS, 0).edit();
    }

    private static void save(SharedPreferences.Editor editor) {
        editor.putLong(NoiseProvider.KEY_CHANGED, System.currentTimeMillis()).apply();
    }

    private static String label(int s) {
        if (s == 0) return "Endless";
        return String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60);
    }

    private void section(LinearLayout layout, String title, String body) {
        TextView heading = new TextView(this);
        heading.setTextSize(18);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        heading.setText(title);
        heading.setPadding(0, 48, 0, 8);
        layout.addView(heading);

        TextView text = new TextView(this);
        text.setTextSize(16);
        text.setText(body);
        layout.addView(text);
    }

    /** Adds a wheel for 0..max with two-digit labels, followed by its unit. */
    private NumberPicker picker(LinearLayout row, String unit, int max, int value) {
        NumberPicker picker = new NumberPicker(this);
        String[] labels = new String[max + 1];
        for (int i = 0; i <= max; i++) labels[i] = String.format(Locale.ROOT, "%02d", i);
        picker.setMinValue(0);
        picker.setMaxValue(max);
        picker.setDisplayedValues(labels);
        picker.setValue(value);
        row.addView(picker);

        TextView text = new TextView(this);
        text.setText(unit);
        text.setPadding(8, 0, 32, 0);
        row.addView(text);
        return picker;
    }
}
