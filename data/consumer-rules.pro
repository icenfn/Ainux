# Ainux :data release rules. Room databases, entities and DAOs are accessed reflectively
# by the Room runtime.

-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao class * { *; }
-keep @androidx.room.DatabaseView class * { *; }
