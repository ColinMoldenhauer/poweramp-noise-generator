package at.colin.noise;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(48, 48, 48, 48);

        TextView label = new TextView(this);
        label.setTextSize(18);
        label.setText("Length of the file tracks (up to " + time(Noise.MAX_SECONDS) + ")");
        layout.addView(label);

        int current = NoiseProvider.seconds(this);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER);
        final NumberPicker hours = picker(row, "h", Noise.MAX_SECONDS / 3600, current / 3600);
        final NumberPicker minutes = picker(row, "min", 59, current / 60 % 60);
        final NumberPicker seconds = picker(row, "s", 59, current % 60);
        layout.addView(row);

        Button save = new Button(this);
        save.setText("Save");
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // commits a value that was typed but not yet confirmed
                hours.clearFocus();
                minutes.clearFocus();
                seconds.clearFocus();
                int total = hours.getValue() * 3600 + minutes.getValue() * 60 + seconds.getValue();
                if (total < 1 || total > Noise.MAX_SECONDS) {
                    toast("Choose between 0:00:01 and " + time(Noise.MAX_SECONDS));
                    return;
                }
                getSharedPreferences(NoiseProvider.PREFS, 0).edit()
                        .putInt(NoiseProvider.KEY_SECONDS, total)
                        .putLong(NoiseProvider.KEY_CHANGED, System.currentTimeMillis())
                        .apply();
                toast("Saved " + time(total) + ". Now rescan in Poweramp.");
            }
        });
        layout.addView(save);

        section(layout, "Stream tracks (endless)",
                "No separate setup and no stream URL needed. \"White noise (stream)\", "
                + "\"Pink noise (stream)\" and \"Brown noise (stream)\" are in the same folder "
                + "as the file tracks. If they are missing, run a full rescan in Poweramp.\n\n"
                + "They play until you stop them. Seeking is not possible, and the length set "
                + "above does not apply.");
        section(layout, "Setup in Poweramp",
                "Settings > Library > Music Folders > Add Folder or Storage, then pick "
                + "\"Noise generator\" in the side menu and tap \"Use this folder\".");

        // scrolls on small screens and in landscape
        ScrollView scroll = new ScrollView(this);
        scroll.addView(layout);
        setContentView(scroll);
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

    private static String time(int s) {
        return String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }
}
