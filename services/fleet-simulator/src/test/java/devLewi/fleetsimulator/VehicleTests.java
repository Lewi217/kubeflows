package devLewi.fleetsimulator;

import static org.assertj.core.api.Assertions.assertThat;

import devLewi.fleetsimulator.Telemetry.Status;
import java.io.InputStream;
import java.time.Instant;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.json.JsonMapper;

class VehicleTests {

	private static RoadRoute route(String id) throws Exception {
		try (InputStream in = new ClassPathResource("routes/" + id + ".geojson").getInputStream()) {
			return RoadRoute.fromGeoJson(new JsonMapper().readTree(in));
		}
	}

	@ParameterizedTest
	@ValueSource(strings = { "nairobi-nyeri", "nyeri-nakuru", "nyeri-nyahururu", "nyahururu-nakuru",
			"nairobi-nyahururu" })
	void departsOnlyWhenFullAndDrivesBothWays(String id) throws Exception {
		RoadRoute route = route(id);
		for (int seed = 0; seed < 20; seed++) {
			Vehicle vehicle = new Vehicle("v", "4nte", route, 0.7, new Random(seed));
			Telemetry before = vehicle.report(10, Instant.EPOCH);
			int departures = 0;
			int arrivals = 0;
			for (int tick = 0; tick < 2000; tick++) {
				vehicle.advance(50);
				Telemetry now = vehicle.report(10, Instant.EPOCH);
				assertThat(now.occupancy()).isBetween(0, 14);
				assertThat(now.latitude()).isBetween(-1.4, 0.2);
				assertThat(now.longitude()).isBetween(35.9, 37.4);
				if (route.electric()) {
					assertThat(now.batteryPercent()).isBetween(5.0, 100.0);
				}
				else {
					assertThat(now.batteryPercent()).isNull();
				}
				assertThat(now.departedAt() != null).isEqualTo(now.status() == Status.EN_ROUTE);
				if (before.status() == Status.EN_ROUTE && now.status() == Status.EN_ROUTE) {
					assertThat(now.departedAt()).isEqualTo(before.departedAt());
				}
				if (before.status() == Status.FILLING && now.status() == Status.EN_ROUTE) {
					departures++;
					assertThat(now.occupancy()).isEqualTo(14);
				}
				if (before.status() == Status.EN_ROUTE && now.status() == Status.FILLING) {
					arrivals++;
					assertThat(now.from()).isEqualTo(before.to());
					assertThat(now.speedKmh()).isZero();
				}
				before = now;
			}
			assertThat(departures).isGreaterThan(1);
			assertThat(arrivals).isGreaterThan(1);
		}
	}

	@Test
	void positionsStartAndEndInTheRightTowns() throws Exception {
		RoadRoute route = route("nairobi-nyeri");
		assertThat(route.positionAt(0).latitude()).isCloseTo(-1.28, org.assertj.core.api.Assertions.within(0.02));
		assertThat(route.positionAt(route.lengthMeters()).latitude()).isCloseTo(-0.42,
				org.assertj.core.api.Assertions.within(0.02));
		assertThat(route.viaStops()).extracting(RoadRoute.Stop::town).containsExactly("Thika", "Karatina");
	}

}
