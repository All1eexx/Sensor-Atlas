-keep class com.all1eexxx.sensoratlas.domain.model.** { *; }

-keep class com.all1eexxx.sensoratlas.widget.** { *; }

-keep class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}
-keep class * extends androidx.lifecycle.ViewModelProvider$Factory { *; }

-keepclassmembernames class kotlinx.** {
    volatile <fields>;
}

-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}

-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
