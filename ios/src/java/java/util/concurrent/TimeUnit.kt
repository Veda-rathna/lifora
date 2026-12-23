package java.util.concurrent

enum class TimeUnit(internal val seconds: Double) { MILLISECONDS(.001), SECONDS(1.0), MINUTES(60.0) }
