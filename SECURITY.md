# Security

Report security and privacy issues using [GitHub private vulnerability reporting](https://github.com/bhatyassir/hisense-dual-sound/security/advisories/new). Include the Dual Sound version, TV model, firmware version, and steps to reproduce. Remove local network addresses, serial numbers, credentials, and unrelated log entries.

Download signed releases from this repository. Compare your APK's SHA-256 with the checksum attached to the release. With Android Build-Tools installed, run `apksigner verify --print-certs DualSound.apk` and compare the signer SHA-256 fingerprint with the value in the release notes. The APK contains the public signing certificate. The private key and its password are kept outside the repository.
