# Keep Room generated implementations and database entities
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# Keep PlaybackService entry point; Media3 1.11.1 modules supply their own consumer ProGuard rules.
-keep class com.namnh.nichee.playback.PlaybackService { *; }
