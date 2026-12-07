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

# --- Room 2.8.5 (KSP) ---------------------------------------------------------
# Room.databaseBuilder() loads the KSP-generated database implementation by
# class-name reflection (AppDatabase_Impl). If R8 strips that generated subclass,
# the builder fails at runtime looking for the "_Impl" suffix class.
-keep class **_Impl extends androidx.room.RoomDatabase { <init>(); }

# Each @Dao interface gets a generated "*_Dao_Impl", instantiated from the
# database impl; keep those generated implementations so the abstract dao()
# accessors return a bound class instead of a stripped one.
-keep class **_Dao_Impl { *; }

# Room reconstructs entity rows via the entity constructor and binds columns off
# the entity fields (generated accessor code, with reflective fallback depending
# on the Room version); keep @Entity classes and their members. Scoped to the
# @Entity annotation, not a blanket wildcard.
-keep @androidx.room.Entity class * { *; }

# The @Dao interfaces are the declared return types of the database accessors;
# keep the interface declarations so generated overrides and query signatures
# survive minification.
-keep @androidx.room.Dao interface * { *; }
