HYF License QR Generator
========================

Issues High-Yield Farming licenses as a QR code image (.bmp) and a .hyflicense file, fully offline.

Run
  Double-click HyfLicenseQR.exe. Keep it in this folder together with the "app" and "runtime"
  folders (the runtime is a private Java 11, so nothing has to be installed).

Use
  1. Signing key:  private.pk8.b64 of the institute (from "java tools/HyfSigner.java genkey").
     Public key:   public.b64 (optional, but recommended: the tool then verifies every license).
  2. Installation ID: the farmer reads it in the app under My Account > License (e.g. 9618-3892-9666-4060).
  3. Tick the entitlements, set the period (6 months / 1 year buttons) and keep or change the serial.
  4. Choose the output folder and press "Generate license QR".
     The tool writes <serial>_<installation>.bmp and .hyflicense and appends a line to issued_licenses.csv.
  5. Copy the .bmp (or the .hyflicense) to the phone by USB or SD card.
     In the app: My Account > License > Import license > choose the file.

Checks
  Before writing, the tool reads the QR code back from the image and verifies the signature with
  the public key. The app verifies the signature again, checks that the license is for its own
  installation ID, and rejects revoked serials.

Notes
  - The app reads QR image FILES (BMP/PNG). It does not scan a QR code with the camera.
  - Do not resize, crop or re-save the BMP with lossy compression; send the original file.
  - Keep private.pk8.b64 on this offline PC only.
  - "Name the signing key (kid)" is needed only after the institute has rotated keys with a .hyfkeys package.

Rebuild
  bash tools/licenseqr/build.sh   (needs a JDK 11+ and Windows' built-in .NET Framework csc.exe)
