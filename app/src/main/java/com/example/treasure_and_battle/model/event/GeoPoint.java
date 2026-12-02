package com.example.treasure_and_battle.model.event;

/** WGS-style latitude/longitude in degrees. Distances and offsets are in metres. */
public final class GeoPoint {
    private static final double EARTH_RADIUS_METERS = 6_371_000;

    public final double latitude;
    public final double longitude;

    public GeoPoint(double latitude, double longitude) {
        this.latitude = latitude;
        this.longitude = longitude;
    }

    public double distanceTo(GeoPoint other) {
        double halfLatDelta = (Math.toRadians(other.latitude) - Math.toRadians(latitude)) / 2;
        double halfLonDelta = Math.toRadians(other.longitude - longitude) / 2;
        double latitudeTerm = Math.sin(halfLatDelta);
        double longitudeTerm = Math.sin(halfLonDelta);
        double haversine = latitudeTerm * latitudeTerm
                + Math.cos(Math.toRadians(latitude)) * Math.cos(Math.toRadians(other.latitude))
                * longitudeTerm * longitudeTerm;
        return 2 * EARTH_RADIUS_METERS * Math.asin(Math.sqrt(Math.min(1, haversine)));
    }

    public GeoPoint offset(double meters, double bearingRadians) {
        double arc = meters / EARTH_RADIUS_METERS;
        double start = Math.toRadians(latitude);
        double lat = Math.asin(Math.sin(start) * Math.cos(arc)
                + Math.cos(start) * Math.sin(arc) * Math.cos(bearingRadians));
        double lonOffset = Math.atan2(Math.sin(bearingRadians) * Math.sin(arc) * Math.cos(start),
                Math.cos(arc) - Math.sin(start) * Math.sin(lat));
        double lon = (longitude + Math.toDegrees(lonOffset) + 540) % 360 - 180;
        return new GeoPoint(Math.toDegrees(lat), lon);
    }
}
