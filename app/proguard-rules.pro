# R8 keep rules of the app. Hilt, Room, SQLCipher, Tink, kotlinx.serialization, coroutines and the Anthropic SDK (incl.
# Jackson, kotlin-reflect and OkHttp) ship their own consumer rules, so none are repeated here; checked with a minified
# smoke test on the emulator (deck sync, study, browser, stats, settings, key check against the API, import, merge,
# export). Add a rule only for a concrete R8 finding, with a comment why.

# Release builds keep no verbose/debug/info logging, also not from libraries (Timber has no tree in release).
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
