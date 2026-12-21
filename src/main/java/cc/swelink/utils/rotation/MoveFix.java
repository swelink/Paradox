package cc.swelink.utils.rotation;

public enum MoveFix {
    OFF,
    STRICT,
    SILENT,
    SPOOF;

    public boolean silent() {
        return this == SILENT || this == SPOOF;
    }
}
