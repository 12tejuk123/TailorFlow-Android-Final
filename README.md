# TailorFlow — Android Studio Project (100% Offline + Native SIM Call & WhatsApp)

A ready-to-open **Android Studio (Kotlin)** project that embeds the full offline **TailorFlow** UI inside a native Android WebView with permanent on-device storage (`tailorflow_local_db.json`) and native Kotlin bridges.

## Open & Run in Android Studio

1. **Unzip** `TailorFlow-Android-Studio.zip`.
2. Open **Android Studio** → **Open** → select the **`TailorFlow-Android`** folder.
3. Wait for **Gradle Sync** to finish (first time requires internet to download Gradle/AndroidX dependencies; after building, the app itself runs **100% offline**).
4. Connect your Android phone (with **USB Debugging** enabled) and click **Run ▶**.
5. To create a shareable APK: **Build → Build Bundle(s) / APK(s) → Build APK(s)**.

## What Works Natively on Your Phone (₹0 Forever)

- **100% Offline Local Storage:** Saved directly to the app's private internal file (`filesDir/tailorflow_local_db.json`) via Kotlin `AndroidBridge.saveData()` / `loadData()`. Zero cloud database, zero server needed.
- **Real Free SIM Calling:** Tapping **Call** invokes `Intent.ACTION_CALL` (asks for Phone permission once; falls back to `Intent.ACTION_DIAL` if denied) using your phone's own unlimited-calling SIM plan.
- **One-Click WhatsApp Sharing:** Tapping **Open wa.me** opens WhatsApp directly with the customer's pickup/trial message pre-filled.
- **Offline Marathi / Hindi / English Voice Preview:** Uses Android's built-in `TextToSpeech` engine (`mr-IN`, `hi-IN`, `en-IN`).
- **Print / Save PDF Invoices & Barcode Tags:** Uses Android's native `PrintManager` so you can save invoices/garment tags as PDF or print wirelessly/over Bluetooth.
- **Unique Customer IDs:** Every new customer gets a permanent unique ID (`CUST-0001`, `CUST-0002`, ...) shown across profiles, measurements, orders, garment tags, and invoices.
