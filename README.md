# ShiftHub: Cloud Staff & Manager Rota Portal (237 - Covent Garden)

**Module:** CS6051 Mobile Applications (Level 6, 15 credits) — London Metropolitan University  
**Assessment:** Coursework 2: Academic Development Report & Android Application  
**Student:** Aavash Sapkota (Student ID: `22081679`)  
**Submitted to:** Svetla Hubenova  
**Package:** `uk.ac.londonmet.shifthub`  
**Submission Date:** 23 December 2026

---

## Submission Deliverables

| Deliverable | Location / Link |
|---|---|
| **Academic Development Report (.docx)** | [docs/ShiftHub_Academic_Report_Final.docx](docs/ShiftHub_Academic_Report_Final.docx) |
| **Short Demo Video (Panopto)** | [Watch Short Demo Video](https://londonmet.cloud.panopto.eu/Panopto/Pages/Viewer.aspx?id=75bb512c-14f8-4ca0-ba45-b528018a7b13&start=0) |
| **Longer Walkthrough Video (Panopto)** | [Watch Longer Walkthrough Video](https://londonmet.cloud.panopto.eu/Panopto/Pages/Viewer.aspx?id=b4abe4ff-0e82-4d97-acca-b52801885460) |
| **Android Source Code (Kotlin / Compose)** | [`app/src/main/kotlin/uk/ac/londonmet/shifthub/`](app/src/main/kotlin/uk/ac/londonmet/shifthub/) |
| **Firestore Security Rules** | [`firestore.rules`](firestore.rules) |

> *Note: Both demo videos are hosted on London Metropolitan University's Panopto platform and require a university account if access is restricted.*

---

## Overview

ShiftHub is a role-based Android rota management application built with **Kotlin**, **Jetpack Compose (Material 3)**, **MVVM architecture**, **Android TextToSpeech**, **Firebase Authentication**, and **Cloud Firestore**.

### Key Features
- **Role-based dashboards:** Separate workflows for **Managers** (weekly 7-day rota matrix, visa lock monitor, publishing controls, leave/availability list, request management) and **Employees** (two-week published schedule, 7-day status strip, availability/holiday logging, shift swap & extra-shift requests, Text-to-Speech schedule readout).
- **20-hour International Student Visa Lock:** Blocks shift saves, swap approvals, and extra-shift approvals that would push a flagged international student above `1,200` minutes (`20.0h`) per week.
- **Overlap guard:** Rejects overlapping shifts on the same date (`start < it.end && end > it.start`) while permitting back-to-back and split shifts.
- **Cloud sync & offline awareness:** Firestore snapshot listeners with `MetadataChanges.INCLUDE` drive pending/cached status indicators, and atomic batched writes handle swap approvals and 2-month rota seeding (`SeederApp`).

---

## Repository Structure

```text
ShiftHub/
├── docs/
│   └── ShiftHub_Academic_Report_Final.docx   # Final formatted Academic Development Report
├── app/
│   └── src/
│       ├── main/kotlin/uk/ac/londonmet/shifthub/
│       │   ├── MainActivity.kt               # Jetpack Compose / Material 3 UI & TTS
│       │   ├── RotaModel.kt                  # ViewModel, state, visa & overlap rules
│       │   ├── RotaRepository.kt             # Firebase Auth & Cloud Firestore repository
│       │   ├── RotaModels.kt                 # Data models & time helper functions
│       │   └── ShiftHubApp.kt                # Application class
│       ├── test/                             # Unit tests
│       └── androidTest/                      # Instrumented UI tests
├── emulator-seed/                            # Seeded local emulator Auth & Firestore data
├── firestore.rules                           # Firestore security rules
├── firebase.json                             # Firebase emulator configuration
├── build.gradle.kts / settings.gradle.kts    # Gradle project config
└── README.md
```

---

## Running Locally (Android Studio)

1. Open the repository root folder in **Android Studio**.
2. Sync Gradle and ensure an **Android 15 (API 35)** virtual device (`Pixel_8_API_35` or equivalent) is configured.
3. The included `app/src/main/res/values/firebase.xml` uses local demo emulator defaults (`demo-shifthub`). To run against the live Firebase console project, supply your own `google-services.json` configuration (not committed to this repository).
4. Start the Firebase Local Emulator Suite (if using local mode) or connect to your Firebase project, then run the app in Android Studio.
