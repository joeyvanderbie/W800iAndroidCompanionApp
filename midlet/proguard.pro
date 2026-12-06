# ProGuard configuration for the W800i MIDlet.
# -injars / -outjars / -libraryjars are passed in by midlet/build.gradle.kts.

# Add CLDC "StackMap" attributes: this replaces Sun's old preverify tool.
-microedition

-keep public class * extends javax.microedition.midlet.MIDlet

# Make the jar as small as possible: old phones have small heaps and slow
# class loading. Mixed-case class names break on some FAT file systems.
-optimizationpasses 3
-overloadaggressively
-repackageclasses ''
-allowaccessmodification
-dontusemixedcaseclassnames
-dontnote
