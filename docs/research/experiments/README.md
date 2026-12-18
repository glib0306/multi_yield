# Evaluation harness

`run.sh` compiles the app's own `Agro`, `ImageMeasure`, `LocalAssistant`, `Qr`, `Row` and `Dates` classes, unchanged,
together with small desktop stand-ins (`src/android/graphics`, `src/org/hyf/farming/data/Db.java`), and runs the
experiments in `src/Experiments.java`. Output is one tab-separated line per measurement.

| Section | What it measures | Results used in the thesis and paper |
|---|---|---|
| retrieval | answers to the 74 questions in `questions.tsv` against the 18 seeded articles (`articles.tsv`) | `../data/r_retrieval.tsv` |
| irrigation | FAO-56 Hargreaves water balance under three weather scenarios, Kc curve, latitude and completeness sensitivity | `../data/r_irrigation.tsv` |
| pest | rice risk rules under the same scenarios and on a temperature x humidity grid | `../data/r_pest.tsv` |
| image | canopy cover, chlorosis/necrosis share and grain count on synthetic images with known ground truth | `../data/r_image.tsv` |
| qr | capacity, encode/decode time and behaviour on corrupted codes | `../data/r_qr.tsv` |
| crypto | ECDSA, PBKDF2, AES-GCM, ECIES and SHA-256 timings with the app's parameters | `../data/r_crypto_desktop.tsv` |

`FtsCheck.java` prints the full-text queries so they can be checked against SQLite FTS4 on the app database
(all 74 candidate sets were identical). `AreaCheck.java` runs the app's polygon area on points from stdin; the WGS 84
reference areas came from `geographiclib` (Karney 2013).

Android runtime figures (`../data/*_android.tsv`) were produced by converting the compiled classes (without
`android/`) to dex with `d8 --min-api 26` and running `dalvikvm -cp h.dex Experiments <dir> <section>` on an
Android 14 x86_64 emulator (LDPlayer). The 64 MiB AES step was skipped there (`crypto-small`) because of the
default dalvikvm heap.

Desktop: Intel Core i5-10210U, 32 GB RAM, Windows 11, OpenJDK 11.0.13.
