package it.mapsauto.prototype;

final class GpsFixFreshness {
    private GpsFixFreshness() {
    }

    static boolean isRecent(long fixTimestampNanos, long nowNanos, long maxAgeNanos) {
        long ageNanos = nowNanos - fixTimestampNanos;
        return fixTimestampNanos > 0 && ageNanos >= 0 && ageNanos <= maxAgeNanos;
    }
}
