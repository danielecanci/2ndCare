# ---------------------------------------------------------------------------
# 2ndCare — regole R8
# Regola generale: tenere il file il più corto possibile. Ogni riga aggiunta
# qui è peso che resta nell'APK o superficie che R8 non può ottimizzare.
# ---------------------------------------------------------------------------

# Numeri di riga negli stack trace, senza nomi dei file originali.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# --- kotlinx.serialization --------------------------------------------------
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**

# I serializer generati devono sopravvivere all'offuscamento.
-keepclassmembers class **$$serializer {
    *** descriptor;
}
-keepclasseswithmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}

# --- OkHttp -----------------------------------------------------------------
# OkHttp fornisce già le sue consumer rules; queste evitano warning su
# provider TLS opzionali che non usiamo.
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# --- Coroutines -------------------------------------------------------------
-dontwarn kotlinx.coroutines.**
