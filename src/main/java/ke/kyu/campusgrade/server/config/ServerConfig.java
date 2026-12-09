package ke.kyu.campusgrade.server.config;

import ke.kyu.campusgrade.common.config.CampusGradeConfig;

import java.time.Duration;
import java.util.Objects;

/**
 * Server-specific configuration view backed by CampusGradeConfig.
 */
public final class ServerConfig {

    private final CampusGradeConfig config;

    public ServerConfig(CampusGradeConfig config) {
        this.config = Objects.requireNonNull(config, "config must not be null");
    }

    public String getRegistryHost() {
        return config.getRegistryHost();
    }

    public int getRegistryPort() {
        return config.getRegistryPort();
    }

    public String getServiceName() {
        return config.getServiceName();
    }

    public String getServerHostname() {
        return config.getServerHostname();
    }

    public int getNotificationWorkers() {
        return config.getNotificationWorkers();
    }

    public Duration getSubscriptionLeaseDuration() {
        return Duration.ofMillis(config.getSubscriptionLeaseMillis());
    }
}
