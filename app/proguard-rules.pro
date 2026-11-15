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

# ExhibitionImageCache hands Coil a java.io.File as a *runtime* model. R8
# cannot see that type through AsyncImage(model: Any), so keep the mapper /
# fetcher chain that decodes a cached file. Without this, the pre-warmed
# exhibition images would silently fall back to the network after minification.
-keep class coil3.map.FileMapper { *; }
-keep class coil3.fetch.FileUriFetcher { *; }
-keep class coil3.fetch.FileUriFetcher$Factory { *; }
# The bundled 256px covers are addressed as file:///android_asset/…, which is a
# different fetcher from a plain File and is equally invisible to R8.
-keep class coil3.fetch.AssetUriFetcher { *; }
-keep class coil3.fetch.AssetUriFetcher$Factory { *; }
# Coil 3 registers its OkHttp network fetcher through ServiceLoader; keep the
# target so the network fallback chain behind a cache miss still works.
-keep class coil3.network.okhttp.internal.OkHttpNetworkFetcherServiceLoaderTarget { *; }
