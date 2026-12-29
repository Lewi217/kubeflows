package devLewi.fleetsimulator;

import org.springframework.amqp.core.TopicExchange;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class FleetSimulatorApplication {

	public static void main(String[] args) {
		SpringApplication.run(FleetSimulatorApplication.class, args);
	}

	/** Created in RabbitMQ on first connection. Survives broker restarts. */
	@Bean
	TopicExchange telemetryExchange() {
		return new TopicExchange("telemetry");
	}

}
