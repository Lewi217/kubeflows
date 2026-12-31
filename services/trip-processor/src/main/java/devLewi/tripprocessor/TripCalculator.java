package devLewi.tripprocessor;

import devLewi.tripprocessor.LiveVehicle.Eta;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** Works out ETAs, delays and speeding from a single report. Keeps no state, so any pod can do it. */
@Component
public class TripCalculator {

	/** Before this much driving, the average speed is too jumpy to use for ETAs. */
	private static final double MIN_SECONDS_FOR_AVERAGE = 600;
	private static final double SLOWEST_AVERAGE_KMH = 10;

	private final TripProperties rules;

	public TripCalculator(TripProperties rules) {
		this.rules = rules;
	}

	LiveVehicle calculate(Telemetry report, Optional<Route> route) {
		boolean speeding = report.speedKmh() > rules.speedLimitKmh();
		if (!report.onTrip()) {
			return new LiveVehicle(report, speeding, false, 0, List.of());
		}
		// Simulated time passes timeScale times faster than the clock.
		double drivenSeconds = Duration.between(report.departedAt(), report.timestamp()).toMillis() / 1000.0
				* report.timeScale();
		double plannedSeconds = report.distanceMeters() / metersPerSecond(rules.plannedSpeedKmh());
		int delayMinutes = (int) Math.max(0, (drivenSeconds - plannedSeconds) / 60);

		double pace = metersPerSecond(rules.plannedSpeedKmh());
		if (drivenSeconds >= MIN_SECONDS_FOR_AVERAGE) {
			pace = Math.max(metersPerSecond(SLOWEST_AVERAGE_KMH), report.distanceMeters() / drivenSeconds);
		}
		double speed = pace;
		List<Eta> etas = route.map(r -> r.stopsFrom(report.from())
			.stream()
			.filter(stop -> stop.distanceMeters() > report.distanceMeters())
			.map(stop -> eta(report, stop, (stop.distanceMeters() - report.distanceMeters()) / speed))
			.toList()).orElse(List.of());
		return new LiveVehicle(report, speeding, delayMinutes >= rules.delayedAfterMinutes(), delayMinutes, etas);
	}

	private static Eta eta(Telemetry report, Route.Stop stop, double secondsAway) {
		return new Eta(stop.town(), (int) Math.round(secondsAway / 60),
				report.timestamp().plusMillis(Math.round(secondsAway / report.timeScale() * 1000)));
	}

	private static double metersPerSecond(double kmh) {
		return kmh / 3.6;
	}

}
