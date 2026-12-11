package kyucampusgrade.common;

import java.rmi.Remote;
import java.rmi.RemoteException;

/**
 * Remote callback implemented by the student client and invoked by the server
 * when marks for a unit are published.
 *
 * NOTE: if the team already has this interface, keep the team's version.
 */
public interface StudentListener extends Remote {
    void markPublished(String unitCode) throws RemoteException;
}
