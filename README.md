# Dust Hunter

CSE 461 robotics project. A phone dashboard for a dust cleaning robot (ESP32).

## Deploy from GitHub with Render

GitHub Pages only hosts static files and cannot run the API the ESP32 needs. This project uses Render for the FastAPI server and its persistent SQLite database; connect the GitHub repository to Render and deploy the included `render.yaml` Blueprint.

1. Push this project to a GitHub repository. Do not commit `robot/dust_hunter/robot_config.h`; it contains Wi-Fi and dashboard credentials.
2. In Render, choose **New + > Blueprint**, connect the GitHub repository, and deploy. The blueprint provisions an always-on web service, a persistent disk for the database, and a generated dashboard password.
3. In the Render service's **Environment** settings, copy the value of `DASHBOARD_PASSWORD`. The username is `dusthunter`; change it in Render if desired.
4. Open the Render service URL on your phone and sign in. Use the same URL for `SERVER` in the ESP32 configuration below.

The ESP32 and phone need internet access, not the same Wi-Fi network. The ESP32 still needs a 2.4 GHz Wi-Fi network. The smallest paid always-on Render plan is configured because a free service can sleep while the robot is polling.

## Run locally

```
python -m venv .venv
.\.venv\Scripts\Activate.ps1
pip install -r requirements.txt
python main.py
```

Open http://localhost:8000 and sign in with `dusthunter` / `change-this-password`. Set `DASHBOARD_USER` and `DASHBOARD_PASSWORD` environment variables before starting the server to override these local defaults.

## Test without the robot

Keep the website running and open a second terminal in the same environment:

```
python test_robot.py
```

This pretend robot checks the air every 10 seconds, so you can see the alert and automatic cleaning quickly. Turn on Auto mode and wait about one minute. Its readings are not real. Do not delete the database when using the real robot.

## Connect the real robot

1. Install the ESP32 board support in Arduino IDE, select your ESP32 board and port, and open `robot/dust_hunter/dust_hunter.ino`.
2. Copy `robot/dust_hunter/robot_config.example.h` to `robot/dust_hunter/robot_config.h`. Set your 2.4 GHz Wi-Fi name/password, Render URL, and the dashboard username/password from Render. The private config file is git-ignored.
3. The example config includes the ISRG Root X1 CA certificate used to verify Render's HTTPS certificate. Keep certificate validation enabled; do not use `setInsecure()`.
4. Check the pin assignments and voltage levels against your actual ESP32 board, motor driver, fan driver, and dust sensor wiring. Upload the sketch and power the robot in clean air to establish its sensor baseline.
5. Open the Render URL on your phone and sign in. Check that the dashboard reports the robot online before issuing a movement command.

The GP2Y1010 sensor output can exceed 3.3 V. Use an appropriate voltage divider before connecting it to an ESP32 ADC pin. Test motor direction with the wheels raised before letting the robot move freely.

## iPhone app

The native SwiftUI app is in `ios/`. It uses the same FastAPI dashboard endpoints and stores the dashboard password in iOS Keychain. GitHub Actions builds an unsigned iOS Simulator app on a macOS runner whenever changes are pushed to `main`.

To download the simulator build, open the repository's **Actions** tab, select the latest **iOS Simulator Build** run, and download the `DustHunter-iOS-simulator` artifact. This artifact runs in an iOS simulator; installing on a physical iPhone requires signing with an Apple Developer account.

For local development on a Mac, install XcodeGen (`brew install xcodegen`), run `cd ios` and `xcodegen generate`, then open `DustHunter.xcodeproj` in Xcode. Select an iPhone simulator and run the `DustHunter` scheme. Enter the API server URL and dashboard credentials. For local robot control, the iPhone and server must share Wi-Fi; iOS asks permission for local network access.

## Android APK

The Android app is in `android/`. GitHub Actions builds a debug APK on pushes to `main`.

1. Open the repository's **Actions** tab and select the latest **Android APK** run.
2. Download the `DustHunter-Android-debug` artifact and extract it.
3. Transfer `app-debug.apk` to the Android phone and install it. Android may ask you to allow installs from that source. This debug APK is for testing, not Play Store distribution.
4. Open Dust Hunter and enter the server URL, dashboard username, and password. For local server URLs, the phone and server must be on the same trusted Wi-Fi network. Credentials stay in memory and must be entered again after restarting the app.

The app permits HTTP for local-network servers. Use HTTPS rather than plain HTTP when connecting over the public internet.

## Folders (MVC)

| Part | Folder | Work |
|---|---|---|
| Model | `models/` | database, robot rules |
| View | `views/`, `static/` | HTML, CSS, JavaScript |
| Controller | `controllers/` | requests from the phone and the ESP32 |

## How it works

- The ESP32 asks the website for a new command 2 times every second. It also sends what it is doing.
- The dashboard and ESP32 API use HTTP Basic authentication over HTTPS when deployed. Set `DASHBOARD_USER` and `DASHBOARD_PASSWORD` in the host environment; copy the same credentials into the ESP32's ignored config header.
- If there is no message for 5 seconds the dashboard shows "Robot offline".
- If a moving robot loses the website for 5 seconds, it stops its motors and fan.
- In Auto mode the robot takes 50 sensor readings every 5 minutes and sends the average.
  After 3 high averages in a row the website shows an alert and tells the robot to clean.
- While the robot works, every button except STOP is locked. The server checks this too.

| Dust index | Air quality |
|---|---|
| 0 - 25 | GOOD |
| 26 - 50 | MODERATE |
| 51 - 75 | POOR |
| 76 - 100 | VERY POOR |
