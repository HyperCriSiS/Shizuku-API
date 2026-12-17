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
}
