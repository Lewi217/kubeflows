package devLewi.Kubeflows;

import jakarta.persistence.Embeddable;

@Embeddable
public record Stop(String town, double latitude, double longitude, int distanceMeters) {
}
