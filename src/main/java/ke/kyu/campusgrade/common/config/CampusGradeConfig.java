package ke.kyu.campusgrade.common.config;

import ke.kyu.campusgrade.common.protocol.ProtocolConstants;

import java.util.HashMap;
import java.util.Map;

/**
 * Runtime configuration for server and client components.
 * Supports defaults, environment variables, JVM system properties, and CLI arguments.
 */
public final class CampusGradeConfig {

    private final String registryHost;
    private final int registryPort;
    private final String serviceName;
    private final String serverHostname;
    private final int notificationWorkers;
    private final long subscriptionLeaseMillis;
    private final long clientTimeoutMillis;
    private final int retryCount;
    private final long retryDelayMillis;

    public CampusGradeConfig(
            String registryHost,
            int registryPort,
            String serviceName,
            String serverHostname,
            int notificationWorkers,
            long subscriptionLeaseMillis,
            long clientTimeoutMillis,
            int retryCount,
            long retryDelayMillis) {
        this.registryHost = registryHost;
        this.registryPort = registryPort;
        this.serviceName = serviceName;
        this.serverHostname = serverHostname;
        this.notificationWorkers = notificationWorkers;
        this.subscriptionLeaseMillis = subscriptionLeaseMillis;
        this.clientTimeoutMillis = clientTimeoutMillis;
        this.retryCount = retryCount;
        this.retryDelayMillis = retryDelayMillis;
    }

    public static CampusGradeConfig load(String[] args) {
        Map<String, String> cli = parseArgs(args);

        String registryHost = resolve(cli, "registryHost", "campusgrade.registry.host",
                "KYU_RMI_REGISTRY_HOST", ProtocolConstants.DEFAULT_REGISTRY_HOST);
        int registryPort = resolveInt(cli, "registryPort", "campusgrade.registry.port",
                "KYU_RMI_REGISTRY_PORT", ProtocolConstants.DEFAULT_REGISTRY_PORT);
        String serviceName = resolve(cli, "serviceName", "campusgrade.service.name",
                "KYU_RMI_SERVICE_NAME", ProtocolConstants.DEFAULT_SERVICE_NAME);
        String serverHostname = resolve(cli, "serverHostname", "java.rmi.server.hostname",
                "KYU_RMI_SERVER_HOSTNAME", ProtocolConstants.DEFAULT_SERVER_HOSTNAME);
        int notificationWorkers = resolveInt(cli, "notificationWorkers", "campusgrade.notification.workers",
                "KYU_NOTIFICATION_WORKERS", ProtocolConstants.DEFAULT_NOTIFICATION_WORKERS);
        long leaseMillis = resolveLong(cli, "leaseMillis", "campusgrade.subscription.leaseMillis",
                "KYU_SUBSCRIPTION_LEASE_MILLIS", ProtocolConstants.DEFAULT_SUBSCRIPTION_LEASE_MILLIS);
        long clientTimeoutMillis = resolveLong(cli, "clientTimeoutMillis", "campusgrade.client.timeoutMillis",
                "KYU_CLIENT_TIMEOUT_MILLIS", ProtocolConstants.DEFAULT_CLIENT_TIMEOUT_MILLIS);
        int retryCount = resolveInt(cli, "retryCount", "campusgrade.client.retryCount",
                "KYU_CLIENT_RETRY_COUNT", ProtocolConstants.DEFAULT_RETRY_COUNT);
        long retryDelayMillis = resolveLong(cli, "retryDelayMillis", "campusgrade.client.retryDelayMillis",
                "KYU_CLIENT_RETRY_DELAY_MILLIS", ProtocolConstants.DEFAULT_RETRY_DELAY_MILLIS);

        return new CampusGradeConfig(
                registryHost,
                registryPort,
                serviceName,
                serverHostname,
                notificationWorkers,
                leaseMillis,
                clientTimeoutMillis,
                retryCount,
                retryDelayMillis);
    }

    private static Map<String, String> parseArgs(String[] args) {
        Map<String, String> map = new HashMap<>();
        if (args == null) {
            return map;
        }
        for (String arg : args) {
            if (arg != null && arg.startsWith("--") && arg.contains("=")) {
                int idx = arg.indexOf('=');
                map.put(arg.substring(2, idx).trim(), arg.substring(idx + 1).trim());
            }
        }
        return map;
    }

    private static String resolve(Map<String, String> cli, String cliKey, String sysProp, String envVar, String def) {
        if (cli.containsKey(cliKey) && !cli.get(cliKey).isBlank()) {
            return cli.get(cliKey);
        }
        String prop = System.getProperty(sysProp);
        if (prop != null && !prop.isBlank()) {
            return prop.trim();
        }
        String env = System.getenv(envVar);
        if (env != null && !env.isBlank()) {
            return env.trim();
        }
        return def;
    }

    private static int resolveInt(Map<String, String> cli, String cliKey, String sysProp, String envVar, int def) {
        String raw = resolve(cli, cliKey, sysProp, envVar, Integer.toString(def));
        return Integer.parseInt(raw);
    }

    private static long resolveLong(Map<String, String> cli, String cliKey, String sysProp, String envVar, long def) {
        String raw = resolve(cli, cliKey, sysProp, envVar, Long.toString(def));
        return Long.parseLong(raw);
    }

    public String getRegistryHost() {
        return registryHost;
    }

    public int getRegistryPort() {
        return registryPort;
    }

    public String getServiceName() {
        return serviceName;
    }

    public String getServerHostname() {
        return serverHostname;
    }

    public int getNotificationWorkers() {
        return notificationWorkers;
    }

    public long getSubscriptionLeaseMillis() {
        return subscriptionLeaseMillis;
    }

    public long getClientTimeoutMillis() {
        return clientTimeoutMillis;
    }

    public int getRetryCount() {
        return retryCount;
    }

    public long getRetryDelayMillis() {
        return retryDelayMillis;
    }
}
