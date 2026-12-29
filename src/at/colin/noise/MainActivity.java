package at.colin.noise;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        build(0);
    }

    private void build(final int scrollY) {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(48, 48, 48, 48);

        section(layout, "Tracks", "Tick the noises to show in Poweramp and tap a length to "
                + "change it, or a picture to edit the cover. Changes are saved at once; rescan in Poweramp afterwards.");
        for (Track t : Track.all(this)) addRow(layout, t);

        Button add = new Button(this);
        add.setText("Add custom noise");
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                editCustom(null);
            }
        });
        layout.addView(add);

        section(layout, "Endless or fixed length",
                "An endless track plays until you stop it, without seeking. With a fixed length, "
                + "a track behaves like a file: you can seek, and Poweramp moves on when it ends.");
        section(layout, "Setup in Poweramp",
                "Settings > Library > Music Folders > Add Folder or Storage, then pick "
                + "\"Noise generator\" in the side menu and tap \"Use this folder\".");

        // scrolls on small screens and in landscape
        final ScrollView scroll = new ScrollView(this);
        scroll.addView(layout);
        setContentView(scroll);
        scroll.post(new Runnable() {
            @Override
            public void run() {
                scroll.scrollTo(0, scrollY);
            }
        });
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        refresh();                                  // a cover may have changed
    }

    /** Redraws after a custom noise changed, keeping the scroll position. */
    private void refresh() {
        View content = ((android.view.ViewGroup) findViewById(android.R.id.content)).getChildAt(0);
        build(content.getScrollY());
    }

    /** Checkbox for showing the noise, a button for its length, and Edit for custom ones. */
    private void addRow(LinearLayout layout, final Track t) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);

        ImageView cover = new ImageView(this);
        cover.setImageBitmap(Cover.render(this, t, 120));
        cover.setContentDescription("Edit cover of " + t.name);
        cover.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivityForResult(new Intent(MainActivity.this, CoverActivity.class)
                        .putExtra(CoverActivity.EXTRA_ID, t.id), 1);
            }
        });
        Cover.roundCorners(cover);
        row.addView(cover, new LinearLayout.LayoutParams(120, 120));

        CheckBox box = new CheckBox(this);
        box.setText(t.name);
        box.setTextSize(18);
        box.setChecked(t.enabled(this));
        row.addView(box, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));

        if (t.custom) {
            Button edit = new Button(this);
            edit.setText("Edit");
            edit.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    editCustom(t);
                }
            });
            row.addView(edit);
        }

        final Button length = new Button(this);
        length.setText(label(t.seconds(this)));
        length.setEnabled(box.isChecked());
        length.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                chooseLength(t, length);
            }
        });
        row.addView(length);

        box.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton v, boolean checked) {
                length.setEnabled(checked);
                t.setEnabled(MainActivity.this, checked);
            }
        });
        layout.addView(row);
    }

    private void chooseLength(final Track t, final Button button) {
        int current = t.seconds(this);
        LinearLayout wheels = new LinearLayout(this);
        wheels.setGravity(Gravity.CENTER);
        final NumberPicker hours = picker(wheels, "h", Noise.MAX_SECONDS / 3600, current / 3600);
        final NumberPicker minutes = picker(wheels, "min", 59, current / 60 % 60);
        final NumberPicker seconds = picker(wheels, "s", 59, current % 60);

        new AlertDialog.Builder(this)
                .setTitle(t.name + " (all zero = endless)")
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
                        t.setSeconds(MainActivity.this, total);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    /** Dialog for a new (existing == null) or existing custom noise. */
    private void editCustom(final Track existing) {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(48, 16, 48, 0);

        final EditText name = new EditText(this);
        name.setHint("Name");
        name.setSingleLine();
        name.setText(existing != null ? existing.name : "My noise");
        form.addView(name);

        final SeekBar slope = slider(form, 24, existing != null ? existing.slope + 12 : 9, SLOPE);
        final SeekBar low = slider(form, FREQUENCIES.length - 1,
                index(existing != null ? existing.low : 20), LOW);
        final SeekBar high = slider(form, FREQUENCIES.length - 1,
                index(existing != null ? existing.high : 20000), HIGH);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(form);
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(existing == null ? "New noise" : "Edit noise")
                .setView(scroll)
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        int from = low.getProgress(), to = high.getProgress();
                        if (from >= to) {
                            Toast.makeText(MainActivity.this, "Not saved: the lowest frequency "
                                    + "must be below the highest.", Toast.LENGTH_LONG).show();
                            return;
                        }
                        String text = name.getText().toString().trim();
                        Track.store(MainActivity.this, Track.custom(
                                existing != null ? existing.id : "custom-" + System.currentTimeMillis(),
                                text.isEmpty() ? "My noise" : text,
                                slope.getProgress() - 12, FREQUENCIES[from], FREQUENCIES[to]), false);
                        refresh();
                    }
                })
                .setNegativeButton("Cancel", null);
        if (existing != null) {
            builder.setNeutralButton("Delete", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    Cover.reset(MainActivity.this, existing);
                    Track.store(MainActivity.this, existing, true);
                    refresh();
                }
            });
        }
        builder.show();
    }

    private static final int[] FREQUENCIES = {20, 30, 40, 60, 80, 100, 150, 200, 300, 400, 500,
            700, 1000, 1500, 2000, 3000, 4000, 6000, 8000, 10000, 12000, 16000, 20000};
    private static final int SLOPE = 0, LOW = 1, HIGH = 2;

    private static int index(int frequency) {
        for (int i = 0; i < FREQUENCIES.length; i++) if (FREQUENCIES[i] >= frequency) return i;
        return FREQUENCIES.length - 1;
    }

    private static String describe(int kind, int progress) {
        if (kind == LOW) return "Lowest frequency: " + FREQUENCIES[progress] + " Hz";
        if (kind == HIGH) return "Highest frequency: " + FREQUENCIES[progress] + " Hz";
        int db = progress - 12;
        return "Tilt: " + (db > 0 ? "+" : "") + db + " dB per octave"
                + (db < 0 ? " (darker)" : db > 0 ? " (brighter)" : " (flat)");
    }

    private SeekBar slider(LinearLayout form, int max, int value, final int kind) {
        final TextView text = new TextView(this);
        text.setPadding(0, 32, 0, 8);
        text.setText(describe(kind, value));
        form.addView(text);
        SeekBar bar = new SeekBar(this);
        bar.setMax(max);
        bar.setProgress(value);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar b, int progress, boolean fromUser) {
                text.setText(describe(kind, progress));
            }

            @Override
            public void onStartTrackingTouch(SeekBar b) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar b) {
            }
        });
        form.addView(bar);
        return bar;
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

    private static String label(int s) {
        if (s == 0) return "Endless";
        return String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60);
    }
}
