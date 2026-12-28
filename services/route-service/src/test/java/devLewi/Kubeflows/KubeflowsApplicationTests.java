package devLewi.Kubeflows;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Runs against a real, throwaway Postgres. Needs Docker. */
@SpringBootTest(properties = "kubeflows.load-routes=true")
@AutoConfigureMockMvc
@Testcontainers
class KubeflowsApplicationTests {

	@Container
	@ServiceConnection
	static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.7-alpine");

	@Autowired
	MockMvc mvc;

	@Autowired
	RouteLoader loader;

	@Test
	void listsAllRoutesWithTheNotice() throws Exception {
		mvc.perform(get("/api/routes"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.notice").value(RouteController.NOTICE))
			.andExpect(jsonPath("$.routes", hasSize(5)))
			.andExpect(jsonPath("$.routes[?(@.id == 'nyeri-nakuru')].operators[*]", contains("2nk", "4nte")));
	}

	@Test
	void returnsOneRouteAsGeoJson() throws Exception {
		mvc.perform(get("/api/routes/nairobi-nyeri"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.type").value("Feature"))
			.andExpect(jsonPath("$.geometry.type").value("LineString"))
			.andExpect(jsonPath("$.geometry.coordinates.length()", greaterThan(100)))
			.andExpect(jsonPath("$.properties.stops[*].town", contains("Nairobi", "Thika", "Karatina", "Nyeri")));
	}

	@Test
	void unknownRouteIsNotFound() throws Exception {
		mvc.perform(get("/api/routes/nowhere")).andExpect(status().isNotFound());
	}

	@Test
	void loadingAgainDoesNotDuplicate() throws Exception {
		loader.run(null);
		mvc.perform(get("/api/routes")).andExpect(jsonPath("$.routes", hasSize(5)));
	}

}
