package devLewi.fleetsimulator;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.AnonymousQueue;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Runs against a real, throwaway RabbitMQ. Needs Docker. */
@SpringBootTest
@Testcontainers
class FleetSimulatorTests {

	@Container
	@ServiceConnection
	static RabbitMQContainer rabbitmq = new RabbitMQContainer("rabbitmq:4.4.2-management-alpine");

	@Autowired
	RabbitTemplate rabbit;

	@Autowired
	TopicExchange exchange;

	@Autowired
	FleetSimulator simulator;

	@Autowired
	JsonMapper json;

	@Test
	void sendsJsonReportsToTheTopicForItsSaccoAndRoute() {
		RabbitAdmin admin = new RabbitAdmin(rabbit);
		admin.declareExchange(exchange);
		Queue mine = new AnonymousQueue();
		Queue other = new AnonymousQueue();
		// One connection for both, because these queues belong to the connection that made them.
		admin.declareQueue(mine);
		admin.declareQueue(other);
		admin.declareBinding(BindingBuilder.bind(mine).to(exchange).with("telemetry.2nk.nyeri-nakuru"));
		admin.declareBinding(BindingBuilder.bind(other).to(exchange).with("telemetry.4nte.*"));

		simulator.tick();

		Message message = rabbit.receive(mine.getName(), 5000);
		assertThat(message).isNotNull();
		JsonNode report = json.readTree(message.getBody());
		assertThat(report.required("sacco").asString()).isEqualTo("2nk");
		assertThat(report.required("routeId").asString()).isEqualTo("nyeri-nakuru");
		assertThat(report.required("vehicleId").asString()).startsWith("2nk-local-");
		assertThat(rabbit.receive(other.getName())).isNull();
	}

}
