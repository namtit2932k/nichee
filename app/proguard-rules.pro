# Keep Room generated implementations and database entities
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# Keep Media3 PlaybackService and MediaSession components
-keep class com.namnh.nichee.playback.PlaybackService { *; }
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**
