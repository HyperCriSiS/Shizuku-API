package moe.shizuku.server;

import moe.shizuku.server.ITsuyuEventListener;

/**
 * The Tsuyu extension of the Shizuku API, from IShizukuService.getTsuyuService. Only for apps the user
 * has allowed. Frozen: a method never changes its id or its parameters, new methods get new ids. The
 * values are in rikka.shizuku.TsuyuConstants.
 */
interface ITsuyuService {

    /** What this server supports on this device, see the CAPABILITY keys. */
    Bundle getCapabilities() = 1;

    /** How the server was started and how long it can be expected to run, see the START keys. */
    Bundle getStartInfo() = 2;

    // Operations. Each returns a RESULT value and takes FLAG values, of which FLAG_DRY_RUN checks
    // everything and changes nothing. None of them works on Tsuyu itself.

    /** Enables the app or disables it for the user, as "pm enable" and "pm disable-user" do. */
    int setAppEnabled(String packageName, boolean enabled, int userId, int flags) = 10;

    /** RESULT_PARTIAL if the system refused some of the packages, RESULT_FAILED if it refused all. */
    int setPackagesSuspended(in String[] packageNames, boolean suspended, int userId, int flags) = 11;

    int forceStop(String packageName, int userId, int flags) = 12;

    /** API 2. Hides the app from the user or shows it again, as "pm hide" and "pm unhide" do. */
    int setAppHidden(String packageName, boolean hidden, int userId, int flags) = 13;

    /**
     * API 2. As "pm enable" and "pm disable" with a component.
     *
     * @param className the full class name of an activity, service, receiver or provider of the app
     * @param state     PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, _ENABLED or _DISABLED
     */
    int setComponentEnabled(String packageName, String className, int state, int userId, int flags) = 14;

    /** API 2. Deletes the data of the app and stops it, as "pm clear" does. */
    int clearAppData(String packageName, int userId, int flags) = 15;

    /** API 2. Deletes the cache of the app, as "pm clear --cache-only" does. */
    int clearAppCache(String packageName, int userId, int flags) = 16;

    /**
     * @param op   the name of the app op, public ("android:camera") or as "appops" prints it ("CAMERA")
     * @param mode an AppOpsManager.MODE value
     */
    int setAppOpMode(String op, String packageName, int userId, int mode, int flags) = 20;

    int grantRuntimePermission(String packageName, String permission, int userId, int flags) = 30;

    int revokeRuntimePermission(String packageName, String permission, int userId, int flags) = 31;

    /** Only for the few settings the server lists, see TsuyuConstants.SETTING_NAMESPACE_GLOBAL. */
    int putSetting(String namespace, String key, String value, int userId, int flags) = 40;

    // Installing. These calls wait until the system is done, so do not make them on the main thread.

    /**
     * API 2. Installs or updates an app from its APK files: one, or the base and its splits. An update
     * needs the same signature and no lower version. The calling app becomes the installer of record.
     *
     * @param packageName the package the APK files are for; the system refuses files of another package
     * @param apks        readable files, for example from ParcelFileDescriptor.open
     */
    int installPackage(String packageName, in ParcelFileDescriptor[] apks, int userId, int flags) = 60;

    /**
     * API 2. Removes the app for the user, as "pm uninstall --user" does. An app that came with the
     * system stays on the device and installExistingPackage brings it back. FLAG_KEEP_DATA keeps its data.
     */
    int uninstallPackage(String packageName, int userId, int flags) = 61;

    /** API 2. Installs an app for the user that the device already has, as "pm install-existing" does. */
    int installExistingPackage(String packageName, int userId, int flags) = 62;

    // Events. The listeners of an app end with its process and with its grant.

    /**
     * @param stream an EVENT value
     * @return a RESULT value: RESULT_UNSUPPORTED where the device has no such stream
     */
    int addEventListener(int stream, ITsuyuEventListener listener) = 50;

    void removeEventListener(int stream, ITsuyuEventListener listener) = 51;
}
