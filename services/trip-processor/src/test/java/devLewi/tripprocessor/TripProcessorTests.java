package devLewi.tripprocessor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import devLewi.tripprocessor.Telemetry.Status;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Runs against real, throwaway RabbitMQ, Postgres and Redis. Needs Docker. */
@SpringBootTest
@Testcontainers
class TripProcessorTests {

	@Container
	@ServiceConnection
	static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.7-alpine");

	@Container
	@ServiceConnection
	static RabbitMQContainer rabbitmq = new RabbitMQContainer("rabbitmq:4.4.2-management-alpine");

	@Container
	@ServiceConnection(name = "redis")
	static GenericContainer<?> redis = new GenericContainer<>("redis:8.12.2-alpine").withExposedPorts(6379);

	@Autowired
	RabbitTemplate rabbit;

	@Autowired
	StringRedisTemplate redisTemplate;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	JsonMapper json;

	@MockitoBean
	RouteCatalog routes;

	@BeforeEach
	void knownRoute() {
		when(routes.find(anyString())).thenReturn(Optional.of(TripCalculatorTests.ROUTE));
	}

	private static final Instant DEPARTED = Instant.parse("2026-01-01T12:00:00Z");

	private void send(String vehicle, Status status, double km, double kmh, int secondsAfterDeparture) {
		boolean driving = status == Status.EN_ROUTE;
		send(json.writeValueAsBytes(new Telemetry(vehicle, "2nk", "nairobi-nyeri", "Nairobi", "Nyeri", status, -1, 37,
				kmh, km * 1000, 14, 14, false, null, 10, driving ? DEPARTED : null,
				DEPARTED.plusSeconds(secondsAfterDeparture))));
	}

	private void send(byte[] body) {
		rabbit.convertAndSend("telemetry", "telemetry.2nk.nairobi-nyeri", body);
	}

	private JsonNode live(String vehicle) {
		Object value = redisTemplate.opsForHash().get("vehicle:" + vehicle, "json");
		return value == null ? null : json.readTree((String) value);
	}

	private Map<String, Object> trip(String vehicle) {
		return jdbc.queryForMap("SELECT * FROM trip_processor.trips WHERE vehicle_id = ?", vehicle);
	}

	private static void eventually(org.awaitility.core.ThrowingRunnable check) {
		await().atMost(Duration.ofSeconds(15)).ignoreExceptions().untilAsserted(check);
	}

	@Test
	void recordsATripFromDepartureToArrival() {
		send("full-trip", Status.EN_ROUTE, 50, 85, 300);
		send("full-trip", Status.EN_ROUTE, 60, 60, 480);
		eventually(() -> {
			assertThat(live("full-trip").required("delayed").asBoolean()).isTrue();
			assertThat(live("full-trip").required("etas")).hasSize(2);
			assertThat(trip("full-trip")).containsEntry("max_speed_kmh", 85.0)
				.containsEntry("max_delay_minutes", 20)
				.containsEntry("arrived_at", null);
		});
		send("full-trip", Status.FILLING, 0, 0, 900);
		eventually(() -> assertThat(trip("full-trip").get("arrived_at")).isNotNull());
	}

	@Test
	void anOlderReportDoesNotReplaceANewerOne() {
		send("late", Status.EN_ROUTE, 60, 60, 400);
		eventually(() -> assertThat(live("late").required("distanceMeters").asDouble()).isEqualTo(60_000));
		send("late", Status.EN_ROUTE, 50, 95, 350);
		// The older report still counts for the trip's top speed, which shows it was handled.
		eventually(() -> assertThat(trip("late")).containsEntry("max_speed_kmh", 95.0));
		assertThat(live("late").required("distanceMeters").asDouble()).isEqualTo(60_000);
	}

	@Test
	void brokenMessagesDoNotBlockGoodOnes() {
		send("not json".getBytes());
		send("{}".getBytes());
		send("after-broken", Status.EN_ROUTE, 10, 60, 60);
		eventually(() -> assertThat(live("after-broken")).isNotNull());
	}

}
