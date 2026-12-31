package devLewi.fleetsimulator;

import devLewi.fleetsimulator.Telemetry.Status;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.random.RandomGenerator;

/**
 * One simulated 14-seater. It fills at a stage, departs when full, drives to the other end,
 * then fills again for the way back. All behaviour here is invented for the demo.
 */
final class Vehicle {

	static final int CAPACITY = 14;

	private static final double BATTERY_PERCENT_PER_KM = 0.4;
	private static final double CHARGE_PERCENT_PER_MINUTE = 1.0;
	private static final double BATTERY_RESERVE_PERCENT = 10;
	private static final double JAMS_PER_HOUR = 0.3;

	private final String id;
	private final String sacco;
	private final RoadRoute route;
	private final double passengersPerMinute;
	private final RandomGenerator random;
	/** The speed this driver settles at. A few drivers settle above the 80 km/h limit. */
	private final double cruisingKmh;

	private Status status;
	private boolean outbound;
	/** Metres driven on the current trip. */
	private double travelled;
	/** Simulated seconds since departure. */
	private double tripSeconds;
	/** Real time of departure; stays the same for the whole trip. */
	private Instant departedAt;
	private double speedKmh;
	private int occupancy;
	private double battery = 100;
	private double jamSeconds;

	Vehicle(String id, String sacco, RoadRoute route, double passengersPerMinute, RandomGenerator random) {
		this.id = id;
		this.sacco = sacco;
		this.route = route;
		this.passengersPerMinute = passengersPerMinute;
		this.random = random;
		this.cruisingKmh = Math.clamp(random.nextGaussian(66, 8), 50, 90);
		this.outbound = random.nextBoolean();
		// Start with most vehicles already on the road, so the map is busy straight away.
		if (random.nextDouble() < 0.7) {
			this.status = Status.EN_ROUTE;
			this.travelled = random.nextDouble() * route.lengthMeters();
			this.speedKmh = cruisingKmh;
			this.tripSeconds = travelled / (cruisingKmh / 3.6);
			this.occupancy = CAPACITY;
			this.battery -= travelled / 1000 * BATTERY_PERCENT_PER_KM;
		}
		else {
			this.status = Status.FILLING;
			this.occupancy = random.nextInt(CAPACITY);
		}
	}

	/** Moves the simulation forward by the given number of simulated seconds. */
	void advance(double seconds) {
		if (status == Status.FILLING) {
			fill(seconds);
		}
		else {
			drive(seconds);
		}
	}

	private void fill(double seconds) {
		occupancy = Math.min(CAPACITY, occupancy + arrivals(passengersPerMinute * seconds / 60));
		battery = Math.min(100, battery + CHARGE_PERCENT_PER_MINUTE * seconds / 60);
		if (occupancy == CAPACITY && hasRangeForTrip()) {
			status = Status.EN_ROUTE;
			travelled = 0;
			tripSeconds = 0;
		}
	}

	private boolean hasRangeForTrip() {
		return !route.electric()
				|| battery >= route.lengthMeters() / 1000 * BATTERY_PERCENT_PER_KM + BATTERY_RESERVE_PERCENT;
	}

	private void drive(double seconds) {
		if (jamSeconds > 0) {
			jamSeconds -= seconds;
			speedKmh = random.nextDouble(5, 15);
		}
		else {
			speedKmh = Math.clamp(cruisingKmh + random.nextGaussian(0, 5), 20, 100);
			if (random.nextDouble() < JAMS_PER_HOUR * seconds / 3600) {
				jamSeconds = random.nextDouble(5, 20) * 60;
			}
		}
		tripSeconds += seconds;
		double before = travelled;
		travelled = Math.min(route.lengthMeters(), travelled + speedKmh / 3.6 * seconds);
		battery = Math.max(0, battery - (travelled - before) / 1000 * BATTERY_PERCENT_PER_KM);
		route.viaStops().stream().mapToDouble(this::distanceOnThisTrip)
			.filter(stop -> before < stop && stop <= travelled)
			.forEach(stop -> swapPassengers());
		if (travelled >= route.lengthMeters()) {
			status = Status.FILLING;
			outbound = !outbound;
			departedAt = null;
			travelled = 0;
			speedKmh = 0;
			occupancy = 0;
			jamSeconds = 0;
		}
	}

	private double distanceOnThisTrip(RoadRoute.Stop stop) {
		return outbound ? stop.distanceMeters() : route.lengthMeters() - stop.distanceMeters();
	}

	/** At a town along the way, a few passengers get off and a few get on. */
	private void swapPassengers() {
		occupancy -= random.nextInt(Math.min(4, occupancy + 1));
		occupancy = Math.min(CAPACITY, occupancy + random.nextInt(4));
	}

	/** Random arrivals around the given average (a Poisson draw). */
	private int arrivals(double average) {
		int count = 0;
		double elapsed = random.nextExponential();
		while (elapsed < average && count < CAPACITY) {
			count++;
			elapsed += random.nextExponential();
		}
		return count;
	}

	Telemetry report(double timeScale, Instant now) {
		if (status == Status.EN_ROUTE && departedAt == null) {
			departedAt = now.minusMillis(Math.round(tripSeconds / timeScale * 1000)).truncatedTo(ChronoUnit.MILLIS);
		}
		RoadRoute.Position position = route.positionAt(outbound ? travelled : route.lengthMeters() - travelled);
		return new Telemetry(id, sacco, route.id(), outbound ? route.firstTown() : route.lastTown(),
				outbound ? route.lastTown() : route.firstTown(), status, round(position.latitude(), 5),
				round(position.longitude(), 5), round(speedKmh, 1), Math.round(travelled), occupancy, CAPACITY,
				route.electric(), route.electric() ? round(battery, 1) : null, timeScale, departedAt, now);
	}

	private static double round(double value, int decimals) {
		double factor = Math.pow(10, decimals);
		return Math.round(value * factor) / factor;
	}

}
