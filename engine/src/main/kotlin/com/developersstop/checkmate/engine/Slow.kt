package com.developersstop.checkmate.engine

/**
 * JUnit category marker for tests that are correct but slow enough to keep out of the default
 * run — currently only perft depth 5 from the start position (~4.87M leaf positions).
 *
 * Lives in the main source tree because build.gradle.kts resolves
 * `excludeCategories("com.developersstop.checkmate.engine.Slow")` against the *compile*
 * classpath: a category interface that only exists in the test tree is not visible there.
 *
 * Opt in with:  ./gradlew :engine:test -PincludeSlowTests=true
 */
class Slow
