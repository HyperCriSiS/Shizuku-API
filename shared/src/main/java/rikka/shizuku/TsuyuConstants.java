package rikka.shizuku;

/** Values of ITsuyuService, the Tsuyu extension of the Shizuku API. */
public class TsuyuConstants {

    /** Raised whenever ITsuyuService gets new methods or values. */
    public static final int API_VERSION = 1;

    // getCapabilities
    /** int: {@link #API_VERSION} of the server. */
    public static final String CAPABILITY_API_VERSION = "tsuyu:api-version";
    /** int: the SDK level of the device. */
    public static final String CAPABILITY_SDK = "tsuyu:sdk";
    /** int: the version code of the Tsuyu build the server is from. */
    public static final String CAPABILITY_SERVER_BUILD = "tsuyu:server-build";
    /** ArrayList of String: the operations that work on this device, by method name. */
    public static final String CAPABILITY_OPS = "tsuyu:ops";
    /** int array: the event streams that work on this device. */
    public static final String CAPABILITY_EVENTS = "tsuyu:events";
}
