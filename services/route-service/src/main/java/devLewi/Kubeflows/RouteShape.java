package devLewi.Kubeflows;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** The road line of a route, stored as GeoJSON geometry text. */
@Entity
@Table(name = "route_shapes")
@Getter
@AllArgsConstructor
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RouteShape {

	@Id
	private String routeId;
	private String geometry;

}
