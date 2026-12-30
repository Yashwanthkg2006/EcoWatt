# EcoWatt — Android Studio Project

A Kotlin + Jetpack Compose Android app prototype based on the supplied EcoWatt project guide.

## Included in this build
- Login / registration preview
- Campus dashboard with power, energy and estimated bill cards
- Classroom, computer lab, library and physics lab views
- Weekly sample usage chart
- Billing estimate with configurable tariff
- Demo relay switch and load-control screen
- Alert threshold configuration and sample alert history
- Rule-based energy assistant preview
- Profile, demo mode, tariff setting and sign out

## Important implementation status
This ZIP is a runnable **UI + local demo prototype**. It does not claim that Firebase Authentication, Firebase Realtime Database, ESP32 telemetry, ACS712 calibration, push notifications, or physical relay switching are connected. The app clearly labels sample values and demo relay controls.

## Open in Android Studio
1. Extract the ZIP.
2. Open Android Studio and choose **Open**.
3. Select the extracted `EcoWatt_Android_Studio` folder.
4. Allow Gradle sync to finish. Internet is needed the first time to download Gradle and Android dependencies.
5. Create an Android emulator (API 24 or higher) or connect an Android phone with USB debugging enabled.
6. Press **Run**.

## Package details
- Application ID: `com.ecowatt.campus`
- Minimum Android: API 24
- Compile SDK: 35
- Kotlin + Jetpack Compose + Material 3

## Firebase integration next steps
1. Create a Firebase project and register Android package `com.ecowatt.campus`.
2. Download `google-services.json` into the `app/` folder.
3. Add the Google Services Gradle plugin and Firebase BoM / Auth / Realtime Database dependencies.
4. Implement authentication and database repositories.
5. Agree a secure database schema and Firebase Security Rules before enabling device writes.

Suggested Realtime Database shape:

```json
{
  "devices": {
    "esp32_main": {
      "areaId": "computer_lab",
      "online": false,
      "lastSeen": 0,
      "telemetry": {
        "voltage": 0,
        "current": 0,
        "power": 0,
        "energyUsed": 0,
        "timestamp": 0
      },
      "control": {
        "requestedRelayState": false,
        "reportedRelayState": false
      }
    }
  }
}
```

The final schema must be shared by the Android app and ESP32 firmware. Use restrictive database rules and authenticated user roles.

## Hardware safety
An ACS712 current sensor alone does not establish accurate real power or billing. Define voltage sensing, calibration, power factor and sampling method. Mains wiring and relay/load tests can cause serious injury or fire and must be designed and supervised by a qualified person. Begin with a safe low-voltage test load.
