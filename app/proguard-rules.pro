# Enum names are stored in the database, in settings and in backup files
# (e.g. "EXPENSE", "MONTHLY", "LIME"), so they must never be renamed or removed.
-keepclassmembers enum app.wallettracker.** { *; }
