# The Anthropic SDK ships its own R8 rules. OpenTelemetry (pulled in by the SDK) references the compile-time-only
# AutoValue annotation, which is absent at runtime.
-dontwarn com.google.auto.value.AutoValue
