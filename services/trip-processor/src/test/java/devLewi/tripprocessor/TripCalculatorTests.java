package devLewi.tripprocessor;

import static org.assertj.core.api.Assertions.assertThat;

import devLewi.tripprocessor.LiveVehicle.Eta;
import devLewi.tripprocessor.Telemetry.Status;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class TripCalculatorTests {

	static final Instant NOW = Instant.parse("2026-01-01T12:00:00Z");
	static final Route ROUTE = new Route("nairobi-nyeri", 150_000, List.of(new Route.Stop("Nairobi", 0),
			new Route.Stop("Thika", 40_000), new Route.Stop("Karatina", 130_000), new Route.Stop("Nyeri", 150_000)));

	private final TripCalculator calculator = new TripCalculator(new TripProperties("", 80, 60, 10));

	/** A report at 10x speed, so one real minute is ten simulated minutes. */
	static Telemetry enRoute(String from, String to, double km, double kmh, int realMinutes) {
		return new Telemetry("2nk-a-01", "2nk", "nairobi-nyeri", from, to, Status.EN_ROUTE, -1, 37, kmh, km * 1000, 14,
				14, false, null, 10, NOW.minusSeconds(realMinutes * 60L), NOW);
	}

	@Test
	void etasUseTheAverageSpeedSoFar() {
		// 60 km in 60 simulated minutes, so 70 km more takes 70 simulated or 7 real minutes.
		LiveVehicle vehicle = calculator.calculate(enRoute("Nairobi", "Nyeri", 60, 65, 6), Optional.of(ROUTE));
		assertThat(vehicle.etas()).containsExactly(new Eta("Karatina", 70, NOW.plusSeconds(420)),
				new Eta("Nyeri", 90, NOW.plusSeconds(540)));
		assertThat(vehicle.delayed()).isFalse();
		assertThat(vehicle.speeding()).isFalse();
	}

	@Test
	void etasWorkInTheOtherDirection() {
		LiveVehicle vehicle = calculator.calculate(enRoute("Nyeri", "Nairobi", 60, 65, 6), Optional.of(ROUTE));
		assertThat(vehicle.etas()).extracting(Eta::town).containsExactly("Thika", "Nairobi");
		assertThat(vehicle.etas()).extracting(Eta::minutesAway).containsExactly(50, 90);
	}

	@Test
	void flagsDelay() {
		// 60 km should take 60 simulated minutes, but took 80.
		LiveVehicle vehicle = calculator.calculate(enRoute("Nairobi", "Nyeri", 60, 50, 8), Optional.of(ROUTE));
		assertThat(vehicle.delayed()).isTrue();
		assertThat(vehicle.delayMinutes()).isEqualTo(20);
	}

	@Test
	void flagsSpeedOnlyAboveTheLimit() {
		assertThat(calculator.calculate(enRoute("Nairobi", "Nyeri", 60, 80, 6), Optional.of(ROUTE)).speeding())
			.isFalse();
		assertThat(calculator.calculate(enRoute("Nairobi", "Nyeri", 60, 80.1, 6), Optional.of(ROUTE)).speeding())
			.isTrue();
	}

	@Test
	void worksWithoutARoute() {
		assertThat(calculator.calculate(enRoute("Nairobi", "Nyeri", 60, 65, 6), Optional.empty()).etas()).isEmpty();
	}

}
