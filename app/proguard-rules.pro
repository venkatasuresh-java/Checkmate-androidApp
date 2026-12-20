# CheckMate R8 rules.
#
# Most of the app needs nothing: Compose, Room and DataStore ship their own consumer rules via
# their AARs. These entries cover the places where reflection would otherwise break under minify.

# ── Room ────────────────────────────────────────────────────────────────────────
# Room validates entity columns against the compiled accessor names. The @ColumnInfo names are
# explicit in GameRecordEntity, so renaming the Kotlin properties is safe — but the generated
# implementation class must not be stripped.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep @androidx.room.Entity class * { *; }

# ── Coroutines debug metadata ───────────────────────────────────────────────────
# Coroutine debug metadata is only needed for stack-trace beautification; R8's default rules from
# kotlinx-coroutines-core cover it. Nothing to add.

# ── Kotlin metadata ─────────────────────────────────────────────────────────────
# Required for kotlin-reflect-free operation of default interface methods and sealed-class
# `entries` under R8's full mode.
-keep class kotlin.Metadata { *; }

# ── Engine ──────────────────────────────────────────────────────────────────────
# The engine is reflection-free; it shrinks freely. Perft and FenGenerator.TestPositions are only
# used by tests, so R8 may strip them from release builds — that is intended and saves a few KB.
