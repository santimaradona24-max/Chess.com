# For the distribution APK only: delete unreachable fixtures, with no optimizing transformations.
-dontoptimize
-dontobfuscate
-keepattributes Exceptions,InnerClasses,EnclosingMethod

# Android instantiates these from the binary manifest. Keep framework-facing lifecycle methods.
-keep class org.arena.capture.MainActivity {
    public <init>();
    public <methods>;
    protected <methods>;
}
-keep class org.arena.capture.CaptureService {
    public <init>();
    public <methods>;
    protected <methods>;
}
-keep class org.arena.capture.FloatingControlService {
    public <init>();
    public <methods>;
    protected <methods>;
}
-keep class org.arena.update.UpdateActivity {
    public <init>();
    public <methods>;
    protected <methods>;
}
-keep class org.arena.update.UpdateResult {
    public <init>();
    public <methods>;
    protected <methods>;
}
