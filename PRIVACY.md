# Privacy Policy (Modified Offline Fork)

> **GPL-3.0 Modification Notice**:
> This document applies to the unofficial modified fork [MangTianYa/MaterialFiles](https://github.com/MangTianYa/MaterialFiles) (modified November 2026), derived from [Material Files](https://github.com/zhanghai/MaterialFiles) originally created by Hai Zhang under GNU GPL v3.0.

## Offline-First Operation & Zero Data Collection

In this modified fork:

- **No Background Network Access**: `android.permission.ACCESS_NETWORK_STATE` and `android.permission.ACCESS_WIFI_STATE` are explicitly removed in `AndroidManifest.xml`. The app never contacts the network on its own.
- **User-Initiated Update Check Only**: `android.permission.INTERNET` is declared solely for the About page's "Check for updates" action. Tapping it requests `https://api.github.com/repos/MangTianYa/MaterialFiles/releases/latest`; if you then choose to install, the release APK is downloaded from `github.com`. No account, device identifier, or personal data is sent, and no other network traffic occurs.
- **No Analytics or Crash Reporting SDKs**: Google Play Services, Google Analytics for Firebase, and Firebase Crashlytics were completely removed from the build configuration and source code.
- **No NAS / Remote Server Code**: FTP server, SMB, SFTP, and WebDAV modules were removed; the app operates solely on local storage, archives, and user-authorized Root/SAF providers.

## On-Device Storage Only

Settings, bookmarks, pane paths, and recent access history (`key_recent_access_entries`) are stored locally on your device via Android `SharedPreferences` and are never transmitted outside your device. You can clear recent access history at any time inside the app's Recent Access panel.

## Permissions Used

Permissions declared by the app (such as `MANAGE_EXTERNAL_STORAGE` / storage access, optional `POST_NOTIFICATIONS` for file jobs, `INTERNET` for the manual update check, `REQUEST_INSTALL_PACKAGES` when opening APK installers or installing an update, and optional Root / Shizuku integration) are used strictly for user-initiated operations. Downloaded update APKs are stored in the app's private cache directory and handed to the system installer through a content URI.

## Contact

For questions specific to this fork, please open an issue at https://github.com/MangTianYa/MaterialFiles/issues.  
For the original upstream project by Hai Zhang, see https://github.com/zhanghai/MaterialFiles.
