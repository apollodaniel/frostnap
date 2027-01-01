# Shizuku creates this class by name, in another process.
-keep class io.github.apollodaniel.frostnap.privileged.PrivilegedService { <init>(android.content.Context); }

# app_process starts this class by name, in another process.
-keep class io.github.apollodaniel.frostnap.privileged.RootMain { public static void main(java.lang.String[]); }

# Keeps line numbers, so a crash report can be read with the mapping file of the release.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
