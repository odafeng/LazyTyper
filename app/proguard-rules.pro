# Keep JNI entry points used by the native libchewing bridge.
-keepclasseswithmembernames class * {
    native <methods>;
}
