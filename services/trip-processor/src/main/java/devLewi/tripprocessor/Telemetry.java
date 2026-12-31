package devLewi.tripprocessor;

import java.time.Instant;

/** One vehicle report, as sent by fleet-simulator. */
public record Telemetry(String vehicleId, String sacco, String routeId, String from, String to, Status status,
		double latitude, double longitude, double speedKmh, double distanceMeters, int occupancy, int capacity,
		boolean electric, Double batteryPercent, double timeScale, Instant departedAt, Instant timestamp) {

	public enum Status {
		FILLING, EN_ROUTE
	}

	boolean onTrip() {
		return status == Status.EN_ROUTE && departedAt != null;
	}

	/** False for messages that are valid JSON but miss something every report needs. */
	boolean complete() {
		return vehicleId != null && sacco != null && routeId != null && from != null && to != null && status != null
				&& timestamp != null && timeScale > 0;
	}

}
