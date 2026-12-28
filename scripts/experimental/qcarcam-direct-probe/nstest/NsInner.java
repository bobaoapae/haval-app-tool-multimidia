public class NsInner {
    static native String probe(boolean init);
    public static String run(boolean init) {
        System.loadLibrary("nstest");
        return probe(init);
    }
}
