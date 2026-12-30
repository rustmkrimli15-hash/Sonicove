# Native extractor and rendering libraries call JVM methods by name.
-keep class com.yausername.** { *; }
-keep class com.arthenica.** { *; }
# ExtraFieldUtils creates ZIP fields by reflection when the bundled runtime first unpacks.
-keep class * implements org.apache.commons.compress.archivers.zip.ZipExtraField {
    public <init>();
}
