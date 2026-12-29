package devLewi.fleetsimulator;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Moves this pod's vehicles and reports each one to RabbitMQ every 5 seconds. */
@Component
public class FleetSimulator {

	private static final Logger log = LoggerFactory.getLogger(FleetSimulator.class);
	private static final int REPORT_SECONDS = 5;

	private final FleetProperties fleet;
	private final RabbitTemplate rabbit;
	private final TopicExchange exchange;
	private final JsonMapper json;
	private final Counter sent;
	private final List<Vehicle> vehicles = new ArrayList<>();
	private boolean brokerDown;

	public FleetSimulator(FleetProperties fleet, RabbitTemplate rabbit, TopicExchange exchange, JsonMapper json,
			MeterRegistry metrics) throws IOException {
		this.fleet = fleet;
		this.rabbit = rabbit;
		this.exchange = exchange;
		this.json = json;
		this.sent = Counter.builder("telemetry.sent").tag("sacco", fleet.sacco()).register(metrics);
		// The end of the pod name keeps vehicle ids unique when several pods run.
		String pod = fleet.podName().substring(fleet.podName().lastIndexOf('-') + 1);
		for (FleetProperties.RouteShare share : fleet.routes()) {
			RoadRoute route = loadRoute(share.id());
			for (int i = 0; i < share.vehicles(); i++) {
				String id = "%s-%s-%02d".formatted(fleet.sacco(), pod, vehicles.size() + 1);
				vehicles.add(new Vehicle(id, fleet.sacco(), route, fleet.passengersPerMinute(), new Random()));
			}
		}
		log.info("Driving {} vehicles for {} at {}x speed", vehicles.size(), fleet.sacco(), fleet.timeScale());
	}

	private RoadRoute loadRoute(String id) throws IOException {
		try (InputStream in = new ClassPathResource("routes/" + id + ".geojson").getInputStream()) {
			return RoadRoute.fromGeoJson(json.readTree(in));
		}
	}

	@Scheduled(fixedRate = REPORT_SECONDS * 1000)
	void tick() {
		Instant now = Instant.now();
		List<Telemetry> reports = vehicles.stream().map(vehicle -> {
			vehicle.advance(REPORT_SECONDS * fleet.timeScale());
			return vehicle.report(fleet.timeScale(), now);
		}).toList();
		try {
			reports.forEach(this::send);
			if (brokerDown) {
				log.info("RabbitMQ is back; sending again");
				brokerDown = false;
			}
		}
		catch (AmqpException ex) {
			// Old positions are worthless, so drop them and try again with the next report.
			if (!brokerDown) {
				log.warn("Cannot reach RabbitMQ; dropping reports until it returns: {}", ex.getMessage());
				brokerDown = true;
			}
		}
	}

	private void send(Telemetry report) {
		Message message = MessageBuilder.withBody(json.writeValueAsBytes(report))
			.setContentType("application/json")
			.setDeliveryMode(MessageDeliveryMode.NON_PERSISTENT)
			.build();
		rabbit.send(exchange.getName(), "telemetry." + report.sacco() + "." + report.routeId(), message);
		sent.increment();
	}

}
