# Shizuku-API for Tsuyu

**The Shizuku API with fixes and the optional Tsuyu extension, as used by [Tsuyu](https://github.com/HyperCriSiS/Tsuyu).**

[![License](https://img.shields.io/github/license/HyperCriSiS/Shizuku-API)](LICENSE)
[![Tsuyu](https://img.shields.io/github/v/release/HyperCriSiS/Tsuyu?label=Tsuyu)](https://github.com/HyperCriSiS/Tsuyu/releases/latest)

This is a fork of the Shizuku API by [RikkaApps](https://github.com/RikkaApps/Shizuku-API), by way of
[thedjchi](https://github.com/thedjchi/Shizuku-API). The Shizuku API itself stays compatible: an app
built against it works with Shizuku, Sui and Tsuyu alike. This fork adds:

- Fixes from an audit of the Binder and `rish` code, and a server that refuses transactions aimed at
  its own binders.
- The **Tsuyu extension**, an optional set of typed operations on top of the Shizuku API.

## 🧩 Tsuyu extension

On a Tsuyu server, apps can use ready-made operations instead of calling hidden Android APIs
themselves. Tsuyu keeps them working across Android versions, and the user can allow or take away
each group of them per app.

- **Apps:** enable or disable, suspend, force stop, hide, switch single components.
- **Install:** install or update from APK files, uninstall for the user, bring back a preinstalled app.
- **Data:** clear the data or the cache of an app.
- **Permissions and app ops:** grant or revoke runtime permissions, set app op modes.
- **Settings:** change Android settings.
- **Events:** get told about package and app op changes instead of polling.
- **Capabilities and start info:** what works on this device, and how the server was started.

Everything lives in `rikka.shizuku.Tsuyu` and `rikka.shizuku.TsuyuConstants`. On plain Shizuku the
helpers return safe defaults, so an app keeps its own Shizuku code as the fallback. The full guide is
in the [Tsuyu developer docs](https://github.com/HyperCriSiS/Tsuyu/blob/master/docs/developer-api.md).

### Add the library

The library is published on JitPack. Add the repository and use these artifacts instead of
`dev.rikka.shizuku`:

```groovy
// settings.gradle
dependencyResolutionManagement {
    repositories {
        maven { url "https://jitpack.io" }
    }
}
```

```groovy
// app/build.gradle
def tsuyu_api = "tsuyu-api-2.0"
implementation "com.github.HyperCriSiS.Shizuku-API:api:$tsuyu_api"
implementation "com.github.HyperCriSiS.Shizuku-API:provider:$tsuyu_api"
```

Use either these artifacts or `dev.rikka.shizuku`, never both: they contain the same classes. The
Shizuku API in them stays compatible, so the app keeps working with Shizuku and Sui. The newest
version is in the [tags](https://github.com/HyperCriSiS/Shizuku-API/tags).

## 📖 Shizuku API guide

The rest of this page is the guide of the upstream project. With Shizuku API, you can call your
Java/JNI code with root/shell (ADB) identity, on [Shizuku](https://github.com/RikkaApps/Shizuku),
[Sui](https://github.com/RikkaApps/Sui) and Tsuyu.

### Requirements

To use Shizuku APIs, you need to guide the user to install Shizuku or Sui first. Both of them require Android 6.0+.

#### Shizuku

Shizuku is a standard Android application. You can guide the users to download Shizuku from https://shizuku.rikka.app/download/. Shizuku works for both rooted and non-rooted devices.

On non-rooted devices, Shizuku needs to be manually restarted with adb every time on boot. Before Android 11, a computer is required to run adb. Android 11 and above have built-in wireless debugging support, and users can start Shizuku directly on the device.

#### Sui

Sui is a [Magisk](https://github.com/topjohnwu/Magisk) module. Magisk requires an unlocked bootloader.

No additional setup is required except for the installation. You can guide the rooted users (searching `su` in `PATH` is enough) to download Sui from Magisk or https://github.com/RikkaApps/Sui.

### Demo

A demo project is provided. See [demo](https://github.com/RikkaApps/Shizuku-API/tree/master/demo) for more.

### Guide

I'll say the difficult words first, using Shizuku APIs is similar to framework or system app development, some experience in developing common applications may not be enough. You have to get used to digging into Android source code to find out how things work, [cs.android.com](https://cs.android.com) and AndroidXref sites will be your best friend.

#### Add dependency

![Maven Central](https://img.shields.io/maven-central/v/dev.rikka.shizuku/api)

```groovy
def shizuku_version = (the version above)
implementation "dev.rikka.shizuku:api:$shizuku_version"

// Add this line if you want to support Shizuku
implementation "dev.rikka.shizuku:provider:$shizuku_version"
```

#### Acquire the Binder

The first step is to acquire the Binder from Shizuku or Sui.

`Shizuku` class provides listeners, `Shizuku#addBinderReceivedListener()` and `Shizuku.addBinderDeadListener()`, that allows you to track the life of the binder. You should call methods in `Shizuku` class when the binder is alive or you will get an `IllegalStateException`.

The steps to get a Binder from Sui and Shizuku are different.

##### Sui

Call `Sui.init(packageName)` before using `Shizuku` class. This method only needs to be called once. If this method returns true, means Sui is installed and available.

For multi-process applications, call this method in every process that needs to use Shizuku API.

Note, request the binder for Sui only requires two times of binder IPC, this is significantly cheaper than initialize Shizuku which uses `ContentProvider`. `Sui.init(packageName)` can be used in main thread, you don't need to worry about performance.

##### Shizuku

Add `ShizukuProvider` to `AndroidManifest.xml`.

```xml
<provider
    android:name="rikka.shizuku.ShizukuProvider"
    android:authorities="${applicationId}.shizuku"
    android:multiprocess="false"
    android:enabled="true"
    android:exported="true"
    android:permission="android.permission.INTERACT_ACROSS_USERS_FULL" />

<!-- android:permission="android.permission.INTERACT_ACROSS_USERS_FULL" is to protect this provider from accessing by normal apps -->
```

For multi-process applications, you need to call `ShizukuProvider.enableMultiProcessSupport()` in every process which needs to use Shizuku API.

Starting from v12.1.0, Sui is initialized automatically in `ShizukuProvider`. You can opt-out this behavior by calling `ShizukuProvider#disableAutomaticSuiInitialization()` before `ShizukuProvider#onCreate()` is called. Unless there are special reasons, apps that support Shizuku should also support Sui, otherwise it will cause user confusion.

#### Request permission

Requesting permission is similar to [requesting runtime permissions](https://developer.android.com/training/permissions/requesting).

A simple example of requesting permission:

```java
private void onRequestPermissionsResult(int requestCode, int grantResult) {
    boolean granted = grantResult == PackageManager.PERMISSION_GRANTED;
    // Do stuff based on the result and the request code
}

private final Shizuku.OnRequestPermissionResultListener REQUEST_PERMISSION_RESULT_LISTENER = this::onRequestPermissionsResult;

@Override
protected void onCreate(Bundle savedInstanceState) {
    // ...
    Shizuku.addRequestPermissionResultListener(REQUEST_PERMISSION_RESULT_LISTENER);
    // ...
}

@Override
protected void onDestroy() {
    // ...
    Shizuku.removeRequestPermissionResultListener(REQUEST_PERMISSION_RESULT_LISTENER);
    // ...
}

private boolean checkPermission(int code) {
  if (Shizuku.isPreV11()) {
    // Pre-v11 is unsupported
    return false;
  }

  if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
    // Granted
    return true;
  } else if (Shizuku.shouldShowRequestPermissionRationale()) {
    // Users choose "Deny and don't ask again"
    return false;
  } else {
    // Request the permission
    Shizuku.requestPermission(code);
    return false;
  }
}
```

#### Differents of the privilege betweent ADB and ROOT

Shizuku can be started with ADB or ROOT, and Sui is a Magisk module, so the privilege could be ADB or ROOT. You can use `Shizuku#getUid()` to check your privilege, for ROOT it returns `0`, for ADB is `2000`.

What ADB can do is significantly different from ROOT:

* In the Android world, the privilege is determined by Android permissions. See [AndroidManifest of Shell](https://cs.android.com/android/platform/superproject/+/master:frameworks/base/packages/Shell/AndroidManifest.xml), all the permission granted to Shell (ADB) are listed here. Be aware, the permission changes under different Android versions.

* In Linux world, the privilege is determined by Shell's uid, capabilities, SELinux context, etc. For example, Shell (ADB) cannot access other apps' data files `/data/user/0/<package>`.

#### Remote binder call

This is a relatively simple way, but what you can do is limited to Binder calls. Therefore, this is only suitable for simple applications.

Shizuku API provides `rikka.shizuku.ShizukuBinderWrapper` class which forward Binder calls to Shizuku service which has ADB or ROOT privilege.

#### UserService

User Service is like [Bound services](https://developer.android.com/guide/components/bound-services) which allows you to run Java or native codes (through JNI). The difference is that the service runs in a different process and as the identity (Linux UID) of root (UID 0) or shell (UID 2000, if the backend is Shizuku and user starts Shizuku with adb).

There are no restrictions on non-SDK APIs in the user service process. However, the User Service process is not a valid Android application process. Therefore, even if you can acquire a `Context` instance, many APIs, such as `Context#registerReceiver` and `Context#getContentResolver` will not work. You will need to dig into Android source code to find out how things work.

Be aware that, to let the service to use the latest code, "Run/Debug configurations" - "Always install with package manager" in Android Studio should be checked.

* Start the User Service

  Use `bindUserService` method. This method has two parameters, `UserServiceArgs` and `ServiceConnection`.

  `UserServiceArgs` is like `Intent` in Bound services, which decides which service will be started and some options.

  `ServiceConnection` is same as Bound services, but only `onServiceConnected` and `onServiceDisconnected` are used.
  
  Unlike Bound service, the service class must implement `IBinder` interface. The usual usage is `public class YourService extends IYouAidlInterface.Stub`.

  The service class can have two constructors, one is default constructor, another is with `Context` parameter available from Shizuku v13. Shizuku v13 will try the constructor with `Context` parameter first. Older Shizuku will always use the default constructor. Beaware that the `Context` does not work as same as `Context` in normal Android application. See "Use Android APIs in user service" below.

  Shizuku uses `tag` from `UserServiceArgs` to determine if the User Service is same. If `tag` is not set, class name will be uses, but class name is unstable after ProGuard/R8. If `version` from `UserServiceArgs` mismatches, a new User Service will be start and "destroy" method (see below) will be called for the old.

* Stop the User Service

  Use `unbindUserService` method. However, the user service process will **NOT** be killed automatically. You need to implement a "destroy" method in your service. The transaction code for that method is `16777115` (use `16777114` in aidl). In this method, you can do some cleanup jobs and call `System.exit()` in the end.

#### The use of non-SDK interfaces

For "Remote binder call", as the APIs are accessed from the app's process, you may need to use [AndroidHiddenApiBypass](https://github.com/LSPosed/AndroidHiddenApiBypass) or any ways you want to bypass restrictions on non-SDK interfaces.

We also provides [HiddenApiRefinePlugin](https://github.com/RikkaApps/HiddenApiRefinePlugin) to help you to programing with hidden APIs conveniently.

## 📝 Changelog

### Tsuyu API 2 (Tsuyu 14.2.1)

- New operations: hide an app, switch single components, clear the data or the cache of an app,
  install or update from APK files, uninstall for the user and bring back a preinstalled app.
- New scopes `SCOPE_INSTALL` and `SCOPE_APP_DATA`, and the flag `FLAG_KEEP_DATA` for uninstalling.
- On a server with API 1 the new helpers answer `RESULT_UNSUPPORTED`, so an app can fall back.

### Tsuyu API 1 (Tsuyu 14.2.0)

- The Tsuyu extension: `Tsuyu.isAvailable()`, capabilities, the scopes of the app and the API version.
- Operations with a dry run: enable or disable an app, suspend, force stop, set app op modes, grant or
  revoke runtime permissions, change settings.
- Event streams for package and app op changes, and the start info of the server.
- Scopes, so the user can allow or take away each group of operations per app.

### Fixes in this fork

- Binder lifecycle and `rish` stream and process handling, from an audit. The API stays compatible.
- The server refuses transactions aimed at its own binders and at the server proof of the manager.
- A user service that does not run as a daemon also ends with its client process if that had unbound before. It kept
  running until the server stopped.
- An app that binds its user service again in `onServiceDisconnected` is connected to the new one. That one ran
  without the app knowing. The fix is in the library, so an app gets it with its next build.
- The same for an app that removes its user service and binds it again at once, as an activity does that turns. That fix
  is in the library as well.
- The other processes of an app that uses `enableMultiProcessSupport` take the service from the provider of the app
  only. Before Android 13 another app could hand them its own binder. The fix is in the library, too.
- The library uses a service only once it has answered, a moment after its binder arrives. Until then `pingBinder` returns
  false, so wait for `OnBinderReceivedListener`. `Sui.init` waits for the answer, for a second at most.
- From thedjchi: a crash in `pingBinder` when the binder dies between checks, and user services on
  MediaTek devices.

### 13.1.5

- Fix `ShizukuProvider#requestBinderForNonProviderProcess` crash on Android 14 (for apps targeting Android 14)

### 13.1.4

- Ask the server to remove `ShizukuServiceConnection` if the server is new enough

### 13.1.3

- Fix the problem that `Shizuku#unbindUserService(remove=false)` does not actually remove the callback

### 13.1.2

- Avoid the use of `CopyOnWriteArrayList#removeIf`, as using it with `coreLibraryDesugaring` enabled will crash on Android 8+

### 13.1.1

- Fix `Shizuku#removeXXXListener` will crash on Android 7.1 and earlier versions

  This is caused by `CopyOnWriteArrayList#removeIf` is not supported (throw an `UnsupportedOperationException`) before Android 8.0. Please note, using `coreLibraryDesugaring` will NOT fix this issue at least in version `2.0.3`.

- Prepare to remove `Shizuku#newProcess`, developers should have to use `UserService` instead

  First, this is already announced two years ago.

  For those who don't understand, `UserService` gives the developer the ability to run their own codes in a different process with root or shell privilege. This is much more powerful than just executing a command. `UserService` can replace `newProcess` in all cases.

  Also, `newProcess` uses texts to communicate , which is not efficient and unreliable. If there are apps that only uses `newProcess` to implement its functions, it loses most of the advantage of using Shizuku.

  Finally, `newProcess` lacks tty support, it is not possible to implement an interactive shell with it. And we already has `rish` that allows users to run an interactive shell with privilege in any terminal app they like.

### 13.1.0

- Breaking change: [desugaring](https://developer.android.com/studio/write/java8-support#library-desugaring) is required if min API of your app is 23
- Listeners now has an optional `Handler` parameter that determines which thread will the listener be called from

### 13.0.0

- The constructor of `UserService` can have a `Context` parameter which value is the `Context` used to create the instance of `UserService`

### 12.2.0

- Fix `onServiceDisconnected` is not called if the UserService is stopped by `Shizuku#unbindUserService`

### 12.1.0

- Automatically initialize Sui if you are using Shizuku
  
  You can opt-out this behavior by calling `ShizukuProvider#disableAutomaticSuiInitialization()` before `ShizukuProvider#onCreate()` is called

- Added a lot more detailed document for most APIs
- Drop pre-v11 support
  
  You don't need to worry about this problem, just show a "not supported" message if the user really uses pre-v11.
  
  - Sui was born after API v11, Sui users are not affected at all.
  - For Shizuku, according to Google Play statistics, more than 95% of users are on v11+. Shizuku drops Android 5 support from v5, many of the remaining 5% are such people who are stuck at super old versions.
  - A useful API, UserService, is added from v11 and stable on v12. I believe that many Shizuku apps already have a "version > 11" check.
  - I really want to drop pre-v11 support since [a possible system issue that may cause system soft reboot (system server crash) on uninstalling Shizuku](https://github.com/RikkaApps/Shizuku/issues/83).

### 12.0.0

- Add `Shizuku#peekUserService` that allows you to check if a specific user service is running
- Add `Shizuku.UserServiceArgs#daemon` that allows you to control if the user service should be run in the "Daemon mode"

## 🔁 Migration guide for existing applications use Shizuku pre-v11
<details>
  <summary>Click to expand</summary>

### Changes

- Dependency changed (see Guide below)
- Self-implemented permission is used from v11, the API is the same to runtime permission (see the demo, and existing runtime permission still works)
- Package name was renamed to `rikka.shizuku` (replace all `moe.shizuku.api.` to `rikka.shizuku.`)
- `ShizukuService` class is renamed to `Shizuku`
- Methods in `Shizuku` class now throw `RuntimeException` on failure rather than `RemoteException` like other Android APIs
- Listeners are moved from `ShizukuProvider` class to `Shizuku` class

### Add support for Sui

- Call `Sui#init()`
- It's better to use check Sui with `Sui#isSui` before using Shizuku only methods in `ShizukuProvider`

</details>

## 📄 License

MIT, like upstream. See [LICENSE](LICENSE).
