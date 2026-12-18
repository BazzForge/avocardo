# Paho uses service loading and reflective logger construction. Keep its implementation
# and provider names intact until an optimised build has passed real broker/TLS tests.
-keep class org.eclipse.paho.** { *; }

# History's embedded dashboard reaches these methods by their JavaScript names.
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Preserve application class names for diagnostics/component compatibility, while
# allowing R8 to shrink and optimise statically reachable application members.
-keepnames class uk.co.avocardo.**
