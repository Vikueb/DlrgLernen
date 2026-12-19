# Release builds keep no verbose/debug/info logging, also not from libraries (Timber has no tree in release).
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
