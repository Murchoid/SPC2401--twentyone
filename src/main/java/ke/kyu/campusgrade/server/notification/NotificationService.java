package ke.kyu.campusgrade.server.notification;

/**
 * Dispatches unit mark publication callbacks asynchronously to subscribed StudentListeners.
 */
public interface NotificationService {

    /**
     * Dispatches markPublished(unitCode) notifications for all active unit subscribers.
     * Must never hold store or subscription locks during remote callbacks.
     */
    void notifyUnitPublished(String unitCode);

    /**
     * Shuts down the underlying notification worker pool cleanly.
     */
    void shutdown();
}
