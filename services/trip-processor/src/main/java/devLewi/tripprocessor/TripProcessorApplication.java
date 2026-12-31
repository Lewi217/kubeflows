package devLewi.tripprocessor;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
@ConfigurationPropertiesScan
public class TripProcessorApplication {

	static final String QUEUE = "trip-processor";

	public static void main(String[] args) {
		SpringApplication.run(TripProcessorApplication.class, args);
	}

	@Bean
	TopicExchange telemetryExchange() {
		return new TopicExchange("telemetry");
	}

	/** All pods share this queue, so each message is handled by one of them. */
	@Bean
	Queue telemetryQueue() {
		// If nothing reads the queue, drop the oldest messages instead of filling the disk.
		return QueueBuilder.durable(QUEUE).maxLength(200_000L).build();
	}

	@Bean
	Binding telemetryBinding(Queue telemetryQueue, TopicExchange telemetryExchange) {
		return BindingBuilder.bind(telemetryQueue).to(telemetryExchange).with("telemetry.#");
	}

}
