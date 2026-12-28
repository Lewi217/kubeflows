package devLewi.Kubeflows;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "routes")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Route {

	@Id
	private String id;
	private String name;
	private boolean electric;
	private int distanceMeters;
	private int durationSeconds;

	@ElementCollection
	@CollectionTable(name = "route_operators", joinColumns = @JoinColumn(name = "route_id"))
	@Column(name = "sacco")
	private Set<String> operators = new HashSet<>();

	@ElementCollection
	@CollectionTable(name = "route_stops", joinColumns = @JoinColumn(name = "route_id"))
	@OrderColumn(name = "stop_order")
	private List<Stop> stops = new ArrayList<>();

	public Route(String id, String name, boolean electric, int distanceMeters, int durationSeconds,
			Set<String> operators, List<Stop> stops) {
		this.id = id;
		this.name = name;
		this.electric = electric;
		this.distanceMeters = distanceMeters;
		this.durationSeconds = durationSeconds;
		this.operators = new HashSet<>(operators);
		this.stops = new ArrayList<>(stops);
	}

}
