# ProGuard rules for Gallery app release build
# Room, Coil, and Media3 ship their own consumer ProGuard rules.

# Keep Room database entity fields/constructors if inspected reflectively
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class com.gallery.app.core.database.entity.** { *; }
-keep class com.gallery.app.core.database.converter.** { *; }
