# Only used to drop the thousands of unused Material icons (about 35 MB).
# All other code is kept unchanged, because JNA, Room and the Bluetooth library use reflection.
-dontobfuscate
-dontoptimize
-dontnote
-dontwarn
-ignorewarnings
-keep class !androidx.compose.material.icons.**,** { *; }
-keepattributes *
