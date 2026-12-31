package devLewi.tripprocessor;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.TransactionException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

@Component
public class TelemetryListener {

	private static final Logger log = LoggerFactory.getLogger(TelemetryListener.class);
	private static final long PAUSE_MILLIS = 2000;

	private final JsonMapper json;
	private final RouteCatalog routes;
	private final TripCalculator calculator;
	private final LiveVehicleStore liveVehicles;
	private final TripHistory history;
	private final Counter processed;
	private final Counter invalid;

	public TelemetryListener(JsonMapper json, RouteCatalog routes, TripCalculator calculator,
			LiveVehicleStore liveVehicles, TripHistory history, MeterRegistry metrics) {
		this.json = json;
		this.routes = routes;
		this.calculator = calculator;
		this.liveVehicles = liveVehicles;
		this.history = history;
		this.processed = metrics.counter("telemetry.processed");
		this.invalid = metrics.counter("telemetry.invalid");
	}

	@RabbitListener(queues = TripProcessorApplication.QUEUE)
	void receive(List<Message> messages) throws InterruptedException {
		List<LiveVehicle> vehicles = new ArrayList<>();
		for (Message message : messages) {
			Telemetry report = parse(message);
			if (report != null) {
				vehicles.add(calculator.calculate(report, routes.find(report.routeId())));
			}
		}
		try {
			vehicles.forEach(liveVehicles::save);
			history.save(vehicles);
		}
		catch (DataAccessException | TransactionException ex) {
			// Failing puts the messages back in the queue. Pause so that we do not retry in a tight loop.
			Thread.sleep(PAUSE_MILLIS);
			throw ex;
		}
		processed.increment(vehicles.size());
	}

	/** A broken message would fail every time, so skip it instead of retrying. */
	private Telemetry parse(Message message) {
		try {
			Telemetry report = json.readValue(message.getBody(), Telemetry.class);
			if (report != null && report.complete()) {
				return report;
			}
			log.warn("Skipping an incomplete message");
		}
		catch (JacksonException ex) {
			log.warn("Skipping a message that is not valid: {}", ex.getOriginalMessage());
		}
		invalid.increment();
		return null;
	}

}
