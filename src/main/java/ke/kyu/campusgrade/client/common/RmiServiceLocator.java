package ke.kyu.campusgrade.client.common;

import ke.kyu.campusgrade.remote.api.GradeService;

import java.rmi.NotBoundException;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.util.Objects;

/**
 * Discovers and looks up the remote GradeService stub from the configured RMI Registry.
 */
public class RmiServiceLocator {

    private final RmiClientConfig clientConfig;

    public RmiServiceLocator(RmiClientConfig clientConfig) {
        this.clientConfig = Objects.requireNonNull(clientConfig, "clientConfig must not be null");
    }

    /**
     * Configures JVM RMI response timeout and looks up GradeService.
     * Note: sun.rmi.transport.tcp.responseTimeout must be set before RMI transport initialization
     * and applies at the JVM transport level; see docs/ARCHITECTURE.md for limitations.
     */
    public GradeService lookupGradeService() throws RemoteException, NotBoundException {
        System.setProperty("sun.rmi.transport.tcp.responseTimeout",
                Long.toString(clientConfig.getClientTimeoutMillis()));
        Registry registry = LocateRegistry.getRegistry(
                clientConfig.getRegistryHost(),
                clientConfig.getRegistryPort());
        return (GradeService) registry.lookup(clientConfig.getServiceName());
    }
}
