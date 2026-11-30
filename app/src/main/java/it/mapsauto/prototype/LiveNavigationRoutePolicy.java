package it.mapsauto.prototype;

final class LiveNavigationRoutePolicy {
    private LiveNavigationRoutePolicy() {
    }

    static boolean shouldCalculateFromGps(boolean hasCalculatedRoute,
                                          boolean routeHasManualOrigin) {
        return !hasCalculatedRoute || routeHasManualOrigin;
    }
}
