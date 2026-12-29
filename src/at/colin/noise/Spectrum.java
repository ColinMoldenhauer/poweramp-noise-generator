package at.colin.noise;

/**
 * Noise with an arbitrary spectrum: a loop computed by inverse FFT from the wanted magnitudes and
 * random phases. Being periodic by construction, the loop has no seam. It repeats after 24 s.
 */
final class Spectrum implements Noise.Source {
    static final int LENGTH = 1 << 20;
    private static final double RMS = 4730;           // same loudness as the white noise, -17 dBFS

    /** Relative amplitude at a frequency in Hz. */
    interface Shape {
        double amplitude(double f);
    }

    private final short[] loop = new short[LENGTH];

    Spectrum(Shape shape) {
        double[] re = new double[LENGTH];
        double[] im = new double[LENGTH];
        java.util.Random random = new java.util.Random(1);
        for (int k = 1; k < LENGTH / 2; k++) {
            double a = shape.amplitude((double) k * Noise.RATE / LENGTH);
            double phase = 2 * Math.PI * random.nextDouble();
            re[k] = a * Math.cos(phase);
            im[k] = a * Math.sin(phase);
            re[LENGTH - k] = re[k];
            im[LENGTH - k] = -im[k];
        }
        fft(re, im);                                   // symmetric input, so the result is real
        double power = 0;
        for (double v : re) power += v * v;
        double scale = power > 0 ? RMS / Math.sqrt(power / LENGTH) : 0;
        for (int i = 0; i < LENGTH; i++) {
            loop[i] = (short) Math.max(-32768, Math.min(32767, Math.round(re[i] * scale)));
        }
    }

    @Override
    public short sample(long n) {
        return loop[(int) (n & (LENGTH - 1))];
    }

    /** Power rising by slope dB per octave, limited to [low, high] Hz. */
    static Shape tilted(final double slope, final double low, final double high) {
        return new Shape() {
            @Override
            public double amplitude(double f) {
                if (f < low || f > high) return 0;
                return Math.pow(f / 1000, slope / (20 * Math.log10(2)));
            }
        };
    }

    /** Inverse A-weighting, an approximation of equal loudness; the boost is limited to 30 dB. */
    static Shape grey() {
        return new Shape() {
            @Override
            public double amplitude(double f) {
                if (f < 30 || f > 16000) return 0;
                double s = f * f;
                double a = 148693636.0 * s * s / ((s + 424.36)
                        * Math.sqrt((s + 11599.29) * (s + 544496.41)) * (s + 148693636.0));
                return Math.min(31.6, 1 / (a * 1.2589));
            }
        };
    }

    /** A broad band around 500 Hz. */
    static Shape green() {
        return new Shape() {
            @Override
            public double amplitude(double f) {
                double octaves = Math.log(f / 500) / Math.log(2);
                return Math.exp(-0.5 * octaves * octaves);
            }
        };
    }

    /** In-place radix-2 FFT; the length must be a power of two. */
    private static void fft(double[] re, double[] im) {
        int n = re.length;
        for (int i = 1, j = 0; i < n; i++) {
            int bit = n >> 1;
            for (; (j & bit) != 0; bit >>= 1) j ^= bit;
            j |= bit;
            if (i < j) {
                double t = re[i]; re[i] = re[j]; re[j] = t;
                t = im[i]; im[i] = im[j]; im[j] = t;
            }
        }
        for (int size = 2; size <= n; size <<= 1) {
            double angle = -2 * Math.PI / size;
            for (int k = 0; k < size / 2; k++) {
                double wr = Math.cos(angle * k), wi = Math.sin(angle * k);
                for (int i = k; i < n; i += size) {
                    int j = i + size / 2;
                    double r = re[j] * wr - im[j] * wi, m = re[j] * wi + im[j] * wr;
                    re[j] = re[i] - r;
                    im[j] = im[i] - m;
                    re[i] += r;
                    im[i] += m;
                }
            }
        }
    }
}
