# Only SOCKS Converter

Android checker for SOCKS4/SOCKS5 proxies. It tests a real outbound TLS connection through each proxy, rather than only checking whether its TCP port is open.

- Bulk input: IP:PORT, socks4:// and socks5://
- Automatic SOCKS5 handshake for plain IP:PORT entries
- Optional SOCKS5 username/password in URI user-info
- End-to-end TLS test to www.google.com:443
- Displays only successful proxies
- Lavender background, blue input panel, lilac output panel
- Equal-width Clear / Stop / Start buttons between the panels
- Independent scrolling, copy-all, stop and resume

SOCKS itself has no SNI field, so SNI is intentionally absent. SOCKS4 does not support SOCKS5-style username/password authentication.

## Release signing
A release APK intended for installation and future updates must be signed with one persistent keystore. Configure repository secrets ANDROID_KEYSTORE_BASE64, ANDROID_KEYSTORE_PASSWORD, ANDROID_KEY_ALIAS, ANDROID_KEY_PASSWORD before publishing. Keep the same keystore for every update and increment versionCode in app/build.gradle.


Latest release: 1.2.2. The result panels show healthy counts in each panel header, with total, tested, and remaining proxy counts in a horizontal row below the action buttons.
