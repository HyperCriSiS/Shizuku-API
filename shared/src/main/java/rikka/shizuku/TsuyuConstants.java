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

    // Operations
    /** Check everything, also whether the device supports the operation, and change nothing. */
    public static final int FLAG_DRY_RUN = 1;

    public static final int RESULT_OK = 0;
    /** This Android version has no known way to do it. Nothing was changed. */
    public static final int RESULT_UNSUPPORTED = 1;
    /** An argument is not accepted: an unknown or protected package, op, mode or setting. Nothing was changed. */
    public static final int RESULT_INVALID = 2;
    /** The system refused or failed. */
    public static final int RESULT_FAILED = 3;
    /** The system did it for some of the packages only. */
    public static final int RESULT_PARTIAL = 4;

    /**
     * The only namespace putSetting accepts. Its keys are window_animation_scale,
     * transition_animation_scale and animator_duration_scale, with a number from 0 to 10.
     */
    public static final String SETTING_NAMESPACE_GLOBAL = "global";

    // Events
    /** Apps were added, removed, changed or suspended. Android 14 and later. */
    public static final int EVENT_PACKAGES = 1;
    /** The mode of an app op changed. */
    public static final int EVENT_APP_OPS = 2;

    /** String, {@link #EVENT_PACKAGES}: the action of the broadcast the system sends for the change. */
    public static final String EVENT_ACTION = "tsuyu:action";
    /** String: the package, missing if the event is for several packages or for a whole UID. */
    public static final String EVENT_PACKAGE = "tsuyu:package";
    /** String array, {@link #EVENT_PACKAGES}: the packages of an event for several of them. */
    public static final String EVENT_PACKAGES_LIST = "tsuyu:packages";
    /** int: the UID, -1 if unknown. */
    public static final String EVENT_UID = "tsuyu:uid";
    /** boolean, {@link #EVENT_PACKAGES}: the package is being replaced by an update. */
    public static final String EVENT_REPLACING = "tsuyu:replacing";
    /** String, {@link #EVENT_APP_OPS}: the name of the op as "appops" prints it, as setAppOpMode takes it. */
    public static final String EVENT_OP = "tsuyu:op";
}
