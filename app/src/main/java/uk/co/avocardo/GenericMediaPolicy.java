package uk.co.avocardo;

/** Device-local generic provider policy. Discovery is not consent. */
final class GenericMediaPolicy {
    private GenericMediaPolicy() {}
    static boolean validPackage(String name) {
        return name != null && name.length() <= 255
            && name.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")
            && !name.equals("uk.co.avocardo");
    }
    static boolean discoverable(String name, boolean knownProvider, boolean hasTitle,
                                boolean playing, boolean paused, boolean buffering) {
        return validPackage(name) && !knownProvider && hasTitle
            && (playing || paused || buffering);
    }
    static boolean monitorAllowed(String name, boolean explicitlyEnabled, boolean acknowledged) {
        return validPackage(name) && explicitlyEnabled && acknowledged;
    }
    static boolean historyAllowed(String name, boolean explicitlyEnabled, boolean acknowledged,
                                  boolean historyEnabled, boolean historyAcknowledged) {
        return monitorAllowed(name, explicitlyEnabled, acknowledged)
            && historyEnabled && historyAcknowledged;
    }
}
