package devLewi.fleetsimulator;

import java.time.Instant;

/**
 * One vehicle report. batteryPercent is null for vehicles that are not electric, and departedAt
 * is null while filling. A vehicle id and its departure time together identify one trip.
 */
public record Telemetry(String vehicleId, String sacco, String routeId, String from, String to, Status status,
		double latitude, double longitude, double speedKmh, double distanceMeters, int occupancy, int capacity,
		boolean electric, Double batteryPercent, double timeScale, Instant departedAt, Instant timestamp) {

	public enum Status {
		FILLING, EN_ROUTE
	}

}
