package at.colin.noise;

import android.app.Activity;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(48, 48, 48, 48);

        TextView label = new TextView(this);
        label.setTextSize(18);
        label.setText("Length of the file tracks in minutes (1 to " + Noise.MAX_MINUTES + ")");
        layout.addView(label);

        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setText(String.valueOf(getSharedPreferences(NoiseProvider.PREFS, 0)
                .getInt(NoiseProvider.KEY_MINUTES, Noise.DEFAULT_MINUTES)));
        layout.addView(input);

        Button save = new Button(this);
        save.setText("Save");
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int minutes;
                try {
                    minutes = Integer.parseInt(input.getText().toString());
                } catch (NumberFormatException e) {
                    minutes = 0;
                }
                if (minutes < 1 || minutes > Noise.MAX_MINUTES) {
                    input.setError("Enter 1 to " + Noise.MAX_MINUTES);
                    return;
                }
                getSharedPreferences(NoiseProvider.PREFS, 0).edit()
                        .putInt(NoiseProvider.KEY_MINUTES, minutes)
                        .putLong(NoiseProvider.KEY_CHANGED, System.currentTimeMillis())
                        .apply();
                Toast.makeText(MainActivity.this, "Saved. Now rescan in Poweramp.",
                        Toast.LENGTH_LONG).show();
            }
        });
        layout.addView(save);

        TextView help = new TextView(this);
        help.setText("\nSetup in Poweramp: Settings > Library > Music Folders > Add Folder or Storage, "
                + "then pick \"Noise generator\" in the side menu and tap \"Use this folder\".");
        layout.addView(help);
        setContentView(layout);
    }
}
