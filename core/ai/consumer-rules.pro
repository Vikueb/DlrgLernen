# The Anthropic SDK ships its own R8 rules. OpenTelemetry (pulled in by the SDK) references the compile-time-only
# AutoValue annotation, which is absent at runtime.
-dontwarn com.google.auto.value.AutoValue

# LiteRT-LM (on-device model) ships no R8 rules, but its native library looks up its Kotlin classes, fields and
# callbacks by name (e.g. LiteRtLmJniException, BenchmarkInfo, MessageCallback) and parses messages with Gson.
-keep class com.google.ai.edge.litertlm.** { *; }
