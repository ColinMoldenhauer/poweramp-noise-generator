package at.colin.noise;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Editor for the cover art of one noise. */
public class CoverActivity extends Activity {
    static final String EXTRA_ID = "id";
    private static final int PICK_IMAGE = 1;
    private static final int ASK_MICROPHONE = 2;
    private static final int RATE = 44100;
    private static final int MAX_SECONDS = 4;
    private static final int[] SWATCHES = {0xFFECEFF4, 0xFFE8799C, 0xFF6F4E37, 0xFF4272C4,
            0xFF7A58A8, 0xFF80868F, 0xFF4C8C66, 0xFF232936, 0xFF000000, 0xFFC0392B,
            0xFFE67E22, 0xFFF1C40F};

    private Track track;
    private volatile boolean recording;
    private AlertDialog recordingDialog;
    private ImageView preview;
    private Spinner spinner;
    private Button shuffle;
    private Button removeImage;
    private final List<String> values = new ArrayList<>();   // parallel to the spinner entries

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        for (Track t : Track.all(this)) {
            if (t.id.equals(getIntent().getStringExtra(EXTRA_ID))) track = t;
        }
        if (track == null) {
            finish();
            return;
        }
        setTitle("Cover: " + track.name);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(48, 32, 48, 48);

        preview = new ImageView(this);
        int side = Math.min(getResources().getDisplayMetrics().widthPixels * 2 / 3, Cover.SIZE);
        LinearLayout.LayoutParams square = new LinearLayout.LayoutParams(side, side);
        square.gravity = Gravity.CENTER_HORIZONTAL;
        Cover.roundCorners(preview);
        layout.addView(preview, square);

        addHeading(layout, "Background colour");
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(6);
        int cell = (getResources().getDisplayMetrics().widthPixels - 96) / 6;
        for (final int colour : SWATCHES) {
            View swatch = new View(this);
            GradientDrawable shape = new GradientDrawable();
            shape.setColor(colour);
            shape.setStroke(2, Color.GRAY);
            shape.setCornerRadius(12);
            swatch.setBackground(shape);
            swatch.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Cover.setBackground(CoverActivity.this, track, colour);
                    update();
                }
            });
            GridLayout.LayoutParams params = new GridLayout.LayoutParams();
            params.width = cell - 16;
            params.height = cell - 16;
            params.setMargins(8, 8, 8, 8);
            grid.addView(swatch, params);
        }
        layout.addView(grid);

        LinearLayout hexRow = new LinearLayout(this);
        final EditText hex = new EditText(this);
        hex.setHint("#RRGGBB");
        hex.setSingleLine();
        hexRow.addView(hex, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        hexRow.addView(button("Apply", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String text = hex.getText().toString().trim().replace("#", "");
                if (!text.matches("[0-9a-fA-F]{6}")) {
                    hex.setError("Six hex digits, e.g. 3366CC");
                    return;
                }
                Cover.setBackground(CoverActivity.this, track, 0xFF000000 | Integer.parseInt(text, 16));
                update();
            }
        }));
        layout.addView(hexRow);

        addHeading(layout, "Waveform");
        List<String> labels = new ArrayList<>();
        add(labels, "Default", null);
        add(labels, "None", Cover.NONE);
        for (String name : Cover.presets(this).keySet()) {
            boolean spoken = name.startsWith("spoken-");
            String word = name.replace("spoken-", "").replace("custom", spoken ? "noise" : "custom");
            add(labels, spoken ? "Spoken \"" + word + "\"" : "Trace: " + word, name);
        }
        add(labels, "Random", Cover.RANDOM);
        add(labels, "My voice", Cover.VOICE);
        spinner = new Spinner(this);
        ArrayAdapter<String> adapter =
                new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setSelection(selected());
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position == selected()) return;      // also fires when first shown
                String value = values.get(position);
                if (Cover.VOICE.equals(value) && Cover.voice(CoverActivity.this, track) == null) {
                    spinner.setSelection(selected());     // stays until something is recorded
                    record();
                    return;
                }
                if (Cover.RANDOM.equals(value)) value += new Random().nextLong();
                Cover.setWaveform(CoverActivity.this, track, value);
                update();
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
        layout.addView(spinner);
        shuffle = button("New random waveform", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Cover.setWaveform(CoverActivity.this, track, Cover.RANDOM + new Random().nextLong());
                update();
            }
        });
        layout.addView(shuffle);
        layout.addView(button("Record your voice", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                record();
            }
        }));

        addHeading(layout, "Background image");
        layout.addView(button("Choose image", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                pick.addCategory(Intent.CATEGORY_OPENABLE);
                pick.setType("image/*");
                startActivityForResult(pick, PICK_IMAGE);
            }
        }));
        removeImage = button("Remove image", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Cover.removeImage(CoverActivity.this, track);
                update();
            }
        });
        layout.addView(removeImage);

        addHeading(layout, "Rescan in Poweramp to see changes there.");
        layout.addView(button("Reset to default", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Cover.reset(CoverActivity.this, track);
                spinner.setSelection(0);
                update();
            }
        }));

        ScrollView scroll = new ScrollView(this);
        scroll.addView(layout);
        setContentView(scroll);
        update();
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (request != PICK_IMAGE || result != RESULT_OK || data == null) return;
        try {
            Cover.setImage(this, track, data.getData());
        } catch (Exception e) {
            Toast.makeText(this, "Could not use this image", Toast.LENGTH_LONG).show();
        }
        update();
    }

    /** Asks for the microphone if needed, then records until Done or for a few seconds. */
    private void record() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {Manifest.permission.RECORD_AUDIO}, ASK_MICROPHONE);
            return;
        }
        if (recording) return;
        final AudioRecord recorder;
        try {
            int minimum = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT);
            recorder = new AudioRecord(MediaRecorder.AudioSource.MIC, RATE, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, Math.max(minimum, 8192));
            recorder.startRecording();
        } catch (RuntimeException e) {
            toast("Could not use the microphone");
            return;
        }
        recording = true;
        recordingDialog = new AlertDialog.Builder(this)
                .setTitle("Recording")
                .setMessage("Say something, e.g. \"" + track.name + "\" (up to " + MAX_SECONDS + " s).")
                .setPositiveButton("Done", null)
                .setOnDismissListener(new DialogInterface.OnDismissListener() {
                    @Override
                    public void onDismiss(DialogInterface dialog) {
                        recording = false;
                    }
                })
                .show();

        new Thread("voice") {
            @Override
            public void run() {
                final short[] audio = new short[RATE * MAX_SECONDS];
                int count = 0;
                while (recording && count < audio.length) {
                    int n = recorder.read(audio, count, Math.min(2048, audio.length - count));
                    if (n <= 0) break;
                    count += n;
                }
                recorder.release();
                final int length = count;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        recording = false;
                        if (isDestroyed()) return;
                        recordingDialog.dismiss();
                        if (Cover.setVoice(CoverActivity.this, track, audio, length)) {
                            spinner.setSelection(selected());
                            update();
                        } else {
                            toast("I heard nothing, try again");
                        }
                    }
                });
            }
        }.start();
    }

    @Override
    public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        if (request != ASK_MICROPHONE) return;
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) record();
        else toast("Recording needs the microphone permission");
    }

    @Override
    protected void onPause() {
        super.onPause();
        recording = false;                            // never record in the background
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private void add(List<String> labels, String label, String value) {
        labels.add(label);
        values.add(value);
    }

    /** Spinner position of the stored waveform. */
    private int selected() {
        String stored = Cover.waveform(this, track);
        if (stored != null && stored.startsWith(Cover.RANDOM)) stored = Cover.RANDOM;
        return Math.max(0, values.indexOf(stored));
    }

    private void update() {
        preview.setImageBitmap(Cover.render(this, track, Cover.SIZE));
        String stored = Cover.waveform(this, track);
        shuffle.setVisibility(stored != null && stored.startsWith(Cover.RANDOM) ? View.VISIBLE : View.GONE);
        removeImage.setVisibility(Cover.image(this, track).exists() ? View.VISIBLE : View.GONE);
    }

    private Button button(String text, View.OnClickListener listener) {
        Button button = new Button(this);
        button.setText(text);
        button.setOnClickListener(listener);
        return button;
    }

    private void addHeading(LinearLayout layout, String text) {
        TextView heading = new TextView(this);
        heading.setText(text);
        heading.setTextSize(16);
        heading.setPadding(0, 40, 0, 8);
        layout.addView(heading);
    }
}
