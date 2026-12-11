package ke.kyu.campusgrade.remote.api;

import java.rmi.Remote;
import java.rmi.RemoteException;

/**
 * Remote callback interface exported by student clients to receive unit mark publication notices.
 */
public interface StudentListener extends Remote {

    /**
     * Invoked asynchronously by the server's notification pool when marks for a unit are published.
     *
     * @param unitCode the unit whose marks were published
     * @throws RemoteException if the remote callback fails or the client is unreachable
     */
    void markPublished(String unitCode) throws RemoteException;
}
