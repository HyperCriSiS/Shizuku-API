package rikka.shizuku;

/** Values of ITsuyuService, the Tsuyu extension of the Shizuku API. */
public class TsuyuConstants {

    /** Raised whenever ITsuyuService gets new methods or values. */
    public static final int API_VERSION = 2;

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
    /** int: the SCOPE values the user left to the calling app. */
    public static final String CAPABILITY_SCOPES = "tsuyu:scopes";

    // getStartInfo
    /** int: a START_MODE value. */
    public static final String START_MODE = "tsuyu:start-mode";
    /** The server runs as root and stays until the device restarts. */
    public static final int START_MODE_ROOT = 0;
    /**
     * The server was started through adb. It ends when the device restarts and can end when debugging is
     * turned off or adb restarts, which with wireless debugging also happens when the Wi-Fi network changes.
     */
    public static final int START_MODE_ADB = 1;
    /** long: the milliseconds the server has been running. */
    public static final String START_UPTIME = "tsuyu:start-uptime";
    /** long: the milliseconds without use after which the server stops itself, 0 if it does not. */
    public static final String START_IDLE_TIMEOUT = "tsuyu:start-idle-timeout";

    // Scopes: the parts of its access the user can take from an app. A call outside of them throws a
    // SecurityException. An app that may start processes or user services runs its own code with the
    // identity of the server, so the other scopes limit it only where these two are taken.
    /** System services through the binder wrapper. The user can also name the services. */
    public static final int SCOPE_BINDER = 1;
    /** Processes and the shell. */
    public static final int SCOPE_SHELL = 1 << 1;
    public static final int SCOPE_USER_SERVICE = 1 << 2;
    /** setAppEnabled, setPackagesSuspended, forceStop, and since API 2 setAppHidden and setComponentEnabled. */
    public static final int SCOPE_PACKAGES = 1 << 3;
    /** setAppOpMode. */
    public static final int SCOPE_APP_OPS = 1 << 4;
    /** grantRuntimePermission and revokeRuntimePermission, for runtime permissions. Other permissions also need {@link #SCOPE_SHELL}. */
    public static final int SCOPE_PERMISSIONS = 1 << 5;
    /** putSetting. */
    public static final int SCOPE_SETTINGS = 1 << 6;
    /** {@link #EVENT_PACKAGES}. */
    public static final int SCOPE_EVENT_PACKAGES = 1 << 7;
    /** {@link #EVENT_APP_OPS}. */
    public static final int SCOPE_EVENT_APP_OPS = 1 << 8;
    /** API 2: installPackage, uninstallPackage and installExistingPackage. */
    public static final int SCOPE_INSTALL = 1 << 9;
    /** API 2: clearAppData and clearAppCache. */
    public static final int SCOPE_APP_DATA = 1 << 10;

    // Operations
    /** Check everything, also whether the device supports the operation, and change nothing. */
    public static final int FLAG_DRY_RUN = 1;
    /** uninstallPackage: keep the data and the cache of the app, as "pm uninstall -k" does. */
    public static final int FLAG_KEEP_DATA = 1 << 1;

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
    /** Apps were added, removed, changed or suspended. Android 14 QPR2 and later. */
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
