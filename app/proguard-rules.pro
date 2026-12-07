# The libraries in use (kotlinx.serialization, OkHttp, Hilt, ZXing, Glance) ship their own
# R8 rules, and the app decodes JSON with explicit serializers only, so nothing needs keeping here.
# Keep line numbers so crash reports stay readable.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
