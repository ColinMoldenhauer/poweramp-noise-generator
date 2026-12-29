package at.colin.noise;

/**
 * A virtual 16-bit mono WAV file. Every sample is a pure function of its position,
 * so any byte range can be produced on demand and seeking is consistent.
 */
final class Noise {
    static final int RATE = 44100;
    static final int HOURS = 6;                       // keeps the file below 2 GB
    static final long DATA = (long) RATE * 2 * 3600 * HOURS;
    static final long SIZE = 44 + DATA;
    static final int WHITE = 0, PINK = 1, BROWN = 2;

    private static final byte[] HEADER = header();

    private static byte[] header() {
        java.nio.ByteBuffer b = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes()).putInt((int) (SIZE - 8)).put("WAVEfmt ".getBytes());
        b.putInt(16).putShort((short) 1).putShort((short) 1).putInt(RATE).putInt(RATE * 2);
        b.putShort((short) 2).putShort((short) 16).put("data".getBytes()).putInt((int) DATA);
        return b.array();
    }

    /** Uniform value in [-1, 1) derived from (stream, index). SplitMix64 finalizer. */
    private static double rnd(int stream, long i) {
        long z = i * 0x9E3779B97F4A7C15L + stream * 0xD1B54A32D192ED03L + 0x632BE59BD9B4E019L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        z ^= z >>> 31;
        return (z >> 11) * 0x1.0p-52;
    }

    static short sample(int color, long n) {
        double v = 0;
        if (color == WHITE) {
            v = rnd(0, n) * 8192;                     // about -12 dB peak
        } else if (color == PINK) {                   // Voss-McCartney, about -3 dB/octave
            for (int k = 0; k < 16; k++) v += rnd(k, n >> k);
            v *= 2048;
        } else {                                      // about -6 dB/octave, down to ~20 Hz
            double amp = 1;
            for (int k = 0; k < 12; k++) {
                long i = n >> k;
                double t = (n - (i << k)) / (double) (1 << k);
                double a = rnd(k, i);
                v += amp * (a + t * (rnd(k, i + 1) - a));
                amp *= Math.sqrt(2);
            }
            v *= 130;
        }
        return (short) Math.max(-32768, Math.min(32767, Math.round(v)));
    }

    /** Fills out[0..] with up to len bytes starting at file position pos; returns the count. */
    static int read(int color, long pos, int len, byte[] out) {
        if (pos >= SIZE) return 0;
        int count = (int) Math.min(len, SIZE - pos);
        long cached = -1;
        short s = 0;
        for (int i = 0; i < count; i++) {
            long p = pos + i;
            if (p < 44) {
                out[i] = HEADER[(int) p];
                continue;
            }
            long n = (p - 44) >> 1;
            if (n != cached) {
                s = sample(color, n);
                cached = n;
            }
            out[i] = (byte) (((p - 44) & 1) == 0 ? s : s >> 8);
        }
        return count;
    }
}
