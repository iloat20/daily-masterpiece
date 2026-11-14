# kotlinx-serialization: R8 full mode needs the generated serializers and
# their companion lookups kept even when a call site only goes through
# compiled references. (The library ships consumer rules; these are the
# documented belt-and-braces additions.)
-keepattributes *Annotation*, InnerClasses, Signature
-dontnote kotlinx.serialization.**
-keep,includedescriptorclasses class com.dailymasterpiece.app.**$$serializer { *; }
-keepclassmembers class com.dailymasterpiece.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.dailymasterpiece.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Widget RemoteViews are marshalled through the system, but the provider is
# a manifest component and is kept automatically; nothing else in the app
# uses reflection.
