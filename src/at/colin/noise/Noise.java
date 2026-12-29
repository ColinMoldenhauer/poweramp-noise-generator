package at.colin.noise;

/**
 * A virtual 16-bit mono WAV file. Every sample is a pure function of its position,
 * so any byte range can be produced on demand and seeking is consistent.
 */
final class Noise {
    /** Sample at any position, so that files are seekable. */
    interface Source {
        short sample(long n);
    }

    /** The endless, non-repeating generators: WHITE, PINK or BROWN. */
    static Source basic(final int color) {
        return new Source() {
            @Override
            public short sample(long n) {
                return Noise.sample(color, n);
            }
        };
    }

    static final int RATE = 44100;
    static final int DEFAULT_SECONDS = 0;             // 0 = endless
    // longest file below 2^31 bytes, the limit for readers treating WAV sizes as signed: 6:45:47
    static final int MAX_SECONDS = (Integer.MAX_VALUE - 44) / (RATE * 2);
    static final int WHITE = 0, PINK = 1, BROWN = 2;

    static long size(int seconds) {
        return 44 + (long) RATE * 2 * seconds;
    }

    /** WAV header; dataLength -1 writes the largest possible sizes, for endless streams. */
    static byte[] header(long dataLength) {
        java.nio.ByteBuffer b = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes()).putInt(dataLength < 0 ? -1 : (int) (dataLength + 36));
        b.put("WAVEfmt ".getBytes());
        b.putInt(16).putShort((short) 1).putShort((short) 1).putInt(RATE).putInt(RATE * 2);
        b.putShort((short) 2).putShort((short) 16).put("data".getBytes()).putInt((int) dataLength);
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

    /** Writes an endless WAV stream until the reader closes its end. */
    static void stream(Source source, java.io.OutputStream out) throws java.io.IOException {
        out.write(header(-1));
        byte[] buf = new byte[8192];
        for (long n = 0; ; ) {
            for (int i = 0; i < buf.length; i += 2, n++) {
                short s = source.sample(n);
                buf[i] = (byte) s;
                buf[i + 1] = (byte) (s >> 8);
            }
            out.write(buf);
        }
    }

    /** Fills out[0..] with up to len bytes starting at position pos of a file of the given size. */
    static int read(Source source, long size, long pos, int len, byte[] out) {
        if (pos >= size) return 0;
        int count = (int) Math.min(len, size - pos);
        byte[] header = header(size - 44);
        long cached = -1;
        short s = 0;
        for (int i = 0; i < count; i++) {
            long p = pos + i;
            if (p < 44) {
                out[i] = header[(int) p];
                continue;
            }
            long n = (p - 44) >> 1;
            if (n != cached) {
                s = source.sample(n);
                cached = n;
            }
            out[i] = (byte) (((p - 44) & 1) == 0 ? s : s >> 8);
        }
        return count;
    }
}
