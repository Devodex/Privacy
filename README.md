# PrivacySwitch

Samsung hardware Privacy Display intensity automation with Usage Access. No internet, root, Shizuku or accessibility service.

## Finance category
Includes common Swedish and international banks, payment apps, wallets, investing apps and BankID. Classification uses local package names and app labels; hold any app to choose Finance, Automatic, or its original Android category. Categories never automatically change privacy selections.

## Permanent signing
The release workflow expects a repository Actions secret named `PRIVACYSWITCH_SIGNING_BUNDLE`: line 1 is the keystore password; line 2 is the single-line Base64 PKCS12 keystore, containing alias `privacyswitch`. Keep the bundle private and backed up. Never commit it or publish it in an issue. The public certificate SHA-256 fingerprint is `318bf83fd95b8fdf80f32170fd370b580ca737d424b63b188bded2724020705c`. The workflow rejects a different signing certificate. Without the secret, it produces unsigned bootstrap files only; no randomly signed APK will be distributed.

The first permanent-key version replaces earlier debug-signed APKs and requires one final uninstall/reinstall. Later versions using this key and package ID can update in place. Increment versionCode for each release. Avoid exposing secrets to untrusted workflows; review changes before running them.

Experimental; verify privacy switching on-device.

## Detection modes and speeds (v0.4.0)
Usage Access remains default (500 ms). Hybrid uses optional accessibility window events to prompt immediate Usage Access checks, briefly polls at 80 ms, and can raise privacy early on recognized maximum-policy apps. Lowering privacy uses Usage Access confirmation. A configurable fallback catches events not delivered by accessibility. Accessibility-only uses validated activity events without Usage Stats queries, but may miss BankID and other protected apps; it is not recommended for banking. All four interval controls are independent; actual latency and battery impact vary. Accessibility reads only package/class metadata, never screen content. Android may require allowing restricted settings for sideloaded accessibility apps; it is optional.
