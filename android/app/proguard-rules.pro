# The app uses no reflection or serializer-generated classes (JSON is parsed by hand into
# JsonElement), and AndroidX, Compose and Media3 ship their own consumer rules, so nothing
# extra needs keeping. Keep line numbers so Play's crash reports can be de-obfuscated.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
