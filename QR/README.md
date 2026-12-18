# QR — License QR Generator (Windows)

This folder holds the built **HYF License QR Generator**:

```
QR/HyfLicenseQR/HyfLicenseQR.exe     <- double-click to start
QR/HyfLicenseQR/app/                 program (Java)
QR/HyfLicenseQR/runtime/             bundled Java runtime, no install needed
QR/HyfLicenseQR.zip                  the same folder zipped, to copy to the institute PC
```

The built files (~160 MB) are not stored in Git. Build them with Git Bash:

```bash
bash tools/licenseqr/build.sh QR
```

It signs a license for one app installation and saves it as a QR image (`.bmp`) and a
`.hyflicense` file. The farmer imports either file in the app under
*My Account › License › Import license*. Step-by-step use: `QR/HyfLicenseQR/README.txt`
and chapter 13.2 of `userguide.pdf`.
