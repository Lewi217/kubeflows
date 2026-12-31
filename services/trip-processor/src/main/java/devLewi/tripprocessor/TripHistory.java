package devLewi.tripprocessor;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Records every trip in Postgres. Handling the same message twice gives the same result. */
@Component
public class TripHistory {

	private static final String SAVE_TRIP = """
			INSERT INTO trip_processor.trips (vehicle_id, departed_at, sacco, route_id, from_town, to_town,
			    max_speed_kmh, max_delay_minutes, distance_meters, last_seen_at)
			VALUES (:vehicle, :departedAt, :sacco, :route, :from, :to, :speed, :delay, :distance, :seenAt)
			ON CONFLICT (vehicle_id, departed_at) DO UPDATE SET
			    max_speed_kmh = greatest(trips.max_speed_kmh, excluded.max_speed_kmh),
			    max_delay_minutes = greatest(trips.max_delay_minutes, excluded.max_delay_minutes),
			    distance_meters = greatest(trips.distance_meters, excluded.distance_meters),
			    last_seen_at = greatest(trips.last_seen_at, excluded.last_seen_at)
			""";

	/** A vehicle that is filling again has finished its earlier trip. */
	private static final String FINISH_TRIP = """
			UPDATE trip_processor.trips SET arrived_at = :seenAt
			WHERE vehicle_id = :vehicle AND arrived_at IS NULL AND departed_at < :seenAt
			""";

	private final NamedParameterJdbcTemplate jdbc;

	public TripHistory(NamedParameterJdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	@Transactional
	void save(List<LiveVehicle> vehicles) {
		// Always in the same order, so two pods never wait for each other's rows.
		List<LiveVehicle> ordered = vehicles.stream()
			.sorted(Comparator.comparing((LiveVehicle v) -> v.report().vehicleId())
				.thenComparing(v -> v.report().timestamp()))
			.toList();
		jdbc.batchUpdate(SAVE_TRIP, ordered.stream()
			.filter(v -> v.report().onTrip())
			.map(TripHistory::parameters)
			.toArray(SqlParameterSource[]::new));
		jdbc.batchUpdate(FINISH_TRIP, ordered.stream()
			.filter(v -> v.report().status() == Telemetry.Status.FILLING)
			.map(TripHistory::parameters)
			.toArray(SqlParameterSource[]::new));
	}

	private static SqlParameterSource parameters(LiveVehicle vehicle) {
		Telemetry report = vehicle.report();
		return new MapSqlParameterSource().addValue("vehicle", report.vehicleId())
			.addValue("departedAt", timestamp(report.departedAt()))
			.addValue("sacco", report.sacco())
			.addValue("route", report.routeId())
			.addValue("from", report.from())
			.addValue("to", report.to())
			.addValue("speed", report.speedKmh())
			.addValue("delay", vehicle.delayMinutes())
			.addValue("distance", report.distanceMeters())
			.addValue("seenAt", timestamp(report.timestamp()));
	}

	private static Timestamp timestamp(Instant instant) {
		return instant == null ? null : Timestamp.from(instant);
	}

}
