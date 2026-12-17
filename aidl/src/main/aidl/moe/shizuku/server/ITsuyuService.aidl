package moe.shizuku.server;

/**
 * The Tsuyu extension of the Shizuku API, from IShizukuService.getTsuyuService. Only for apps the user
 * has allowed. Frozen: a method never changes its id or its parameters, new methods get new ids. The
 * values are in rikka.shizuku.TsuyuConstants.
 */
interface ITsuyuService {

    /** What this server supports on this device, see the CAPABILITY keys. */
    Bundle getCapabilities() = 1;
}
