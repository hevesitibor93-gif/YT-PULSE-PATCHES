public class bno {
    public static final bno a = new bno(-1, -1, -1);
    public final int b;
    public final int c;
    public final int d;
    public final int e;
    public bno(int sampleRate, int channelCount, int encoding) {
        this.b = sampleRate;
        this.c = channelCount;
        this.d = encoding;
        this.e = -1;
    }
}