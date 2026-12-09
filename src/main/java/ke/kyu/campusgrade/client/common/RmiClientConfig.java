package ke.kyu.campusgrade.client.common;

import ke.kyu.campusgrade.common.config.CampusGradeConfig;

import java.util.Objects;

/**
 * Client-side configuration view for RMI discovery, timeouts, and retries.
 */
public final class RmiClientConfig {

    private final CampusGradeConfig config;

    public RmiClientConfig(CampusGradeConfig config) {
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

    public long getClientTimeoutMillis() {
        return config.getClientTimeoutMillis();
    }

    public int getRetryCount() {
        return config.getRetryCount();
    }

    public long getRetryDelayMillis() {
        return config.getRetryDelayMillis();
    }
}
