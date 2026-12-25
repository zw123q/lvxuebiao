# Release 1.0. R8 may otherwise rename / remove classes that are instantiated
# by name from layouts (SoftSwitch, ProgressRingView) or by the system
# (manifest receivers, activity intent extras). Keeping the app package is
# tiny and safe; library shrinking still applies to dependencies.
-keep class com.example.studyreminder.** { *; }
