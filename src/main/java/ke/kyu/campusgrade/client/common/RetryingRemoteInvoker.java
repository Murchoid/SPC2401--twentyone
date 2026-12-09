package ke.kyu.campusgrade.client.common;

import ke.kyu.campusgrade.common.exception.CampusGradeException;

import java.rmi.RemoteException;
import java.util.Objects;

/**
 * Reusable client-side invoker that retries transient RemoteException failures
 * while propagating domain CampusGradeException errors immediately without retry.
 *
 * Note: A RemoteException (for example, a lost reply after server execution) does not
 * guarantee the server did not execute the request. Callers must preserve the same
 * requestId across retries of submitMark so the server can deduplicate safely.
 */
public class RetryingRemoteInvoker {

    @FunctionalInterface
    public interface RemoteCall<T> {
        T execute() throws RemoteException, CampusGradeException;
    }

    private final int maxRetries;
    private final long retryDelayMillis;

    public RetryingRemoteInvoker(RmiClientConfig config) {
        Objects.requireNonNull(config, "config must not be null");
        this.maxRetries = Math.max(0, config.getRetryCount());
        this.retryDelayMillis = Math.max(0L, config.getRetryDelayMillis());
    }

    public <T> T invoke(String operationName, RemoteCall<T> call)
            throws RemoteException, CampusGradeException {
        // TODO: Execute call; on RemoteException retry up to maxRetries with retryDelayMillis sleep.
        // On CampusGradeException, rethrow immediately without retrying.
        throw new UnsupportedOperationException("TODO: implement RetryingRemoteInvoker.invoke");
    }
}
