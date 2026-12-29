package at.colin.noise;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;

public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        TextView t = new TextView(this);
        t.setPadding(48, 48, 48, 48);
        t.setTextSize(18);
        t.setText("In Poweramp: Settings > Library > Music Folders > Add Folder or Storage, "
                + "then pick \"Noise generator\" in the side menu and tap \"Use this folder\".");
        setContentView(t);
    }
}
