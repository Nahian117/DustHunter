// Dust Hunter - ESP32 code
// Parts: ESP32, L298N motor driver, fan (relay or MOSFET), buzzer, GP2Y1010 dust sensor
// No extra library is needed.
#include <WiFi.h>
#include <HTTPClient.h>
#include <WiFiClientSecure.h>
#include "robot_config.h"

// Keep Wi-Fi, dashboard credentials, server URL, and CA certificate in robot_config.h.

// pins (change them to match your wiring)
const int LEFT_1 = 25, LEFT_2 = 26, RIGHT_1 = 27, RIGHT_2 = 33;
const int FAN = 32, BUZZER = 23;
const int SENSOR_LED = 19;   // LOW = sensor LED on
const int SENSOR = 34;       // must be pin 32-39, the other analog pins stop working with Wi-Fi

// test these on your floor and change the numbers
const int DIRTY_VALUE = 3000;              // sensor value in very dusty air
const int TURN_TIME = 400;                 // ms to turn 1/8 of a circle
const int CLEAN_TIME = 5000;               // ms to drive forward while cleaning
const unsigned long CHECK_TIME = 300000;   // 5 minutes

// ---------- values ----------
String state = "IDLE";
String command = "";          // new command from the website
long lastId = 0;
bool firstSync = true;
bool autoMode = false;
bool checkNow = true;
int baseline = 0;             // sensor value in clean air
unsigned long lastCheck = 0, lastSync = 0, lastContact = 0;
long turnedTime = 0;          // how long we turned since home
long drivenTime = 0;          // how long we drove since home

// ---------- motors and fan ----------
void motors(int l1, int l2, int r1, int r2) {
  digitalWrite(LEFT_1, l1);
  digitalWrite(LEFT_2, l2);
  digitalWrite(RIGHT_1, r1);
  digitalWrite(RIGHT_2, r2);
}

void stopAll() {
  motors(LOW, LOW, LOW, LOW);
  digitalWrite(FAN, LOW);
  digitalWrite(BUZZER, LOW);
}

// ---------- website ----------
void syncWebsite() {
  lastSync = millis();
  if (WiFi.status() != WL_CONNECTED) return;   // the ESP32 reconnects by itself

  long nextCheck = 0;
  if (autoMode && !checkNow && millis() - lastCheck < CHECK_TIME) {
    nextCheck = (CHECK_TIME - (millis() - lastCheck)) / 1000;
  }

  HTTPClient http;
  WiFiClientSecure secureClient;
  secureClient.setCACert(ROOT_CA);
  http.setConnectTimeout(800);
  http.setTimeout(800);
  http.begin(secureClient, String(SERVER) + "/robot/sync?state=" + state + "&command_id=" + lastId + "&next_check=" + nextCheck);
  http.setAuthorization(DASHBOARD_USER, DASHBOARD_PASSWORD);

  if (http.GET() == 200) {
    // answer looks like: 7,CLEAN,1
    String answer = http.getString();
    int a = answer.indexOf(',');
    int b = answer.lastIndexOf(',');
    long id = answer.substring(0, a).toInt();
    autoMode = answer.substring(b + 1).toInt() == 1;
    lastContact = millis();

    if (id != lastId) {
      lastId = id;
      if (!firstSync) command = answer.substring(a + 1, b);   // ignore an old command after a restart
    }
    firstSync = false;
  }
  http.end();
}

void sendReading(int dust, String type) {
  // try 3 times, so a reading is not lost easily
  for (int i = 0; i < 3; i++) {
    HTTPClient http;
    WiFiClientSecure secureClient;
    secureClient.setCACert(ROOT_CA);
    http.setConnectTimeout(800);
    http.setTimeout(800);
    http.begin(secureClient, String(SERVER) + "/robot/reading?dust=" + dust + "&type=" + type);
    http.setAuthorization(DASHBOARD_USER, DASHBOARD_PASSWORD);
    int code = http.POST("");
    http.end();
    if (code == 200) return;
    delay(200);
  }
}

// Wait, but keep listening to the website.
// Returns false when STOP is pressed or the connection is lost.
bool waitOrStop(unsigned long ms) {
  unsigned long start = millis();
  while (millis() - start < ms) {
    if (millis() - lastSync >= 500) syncWebsite();
    if (command == "STOP" || millis() - lastContact > 5000) {
      stopAll();
      return false;
    }
    delay(5);
  }
  return true;
}

// ---------- dust sensor ----------
int readSensor() {
  // average of 50 readings, the sensor LED is on only while reading
  long total = 0;
  for (int i = 0; i < 50; i++) {
    digitalWrite(SENSOR_LED, LOW);
    delayMicroseconds(280);
    total += analogRead(SENSOR);
    delayMicroseconds(40);
    digitalWrite(SENSOR_LED, HIGH);
    delay(10);
  }
  return total / 50;
}

int readDust() {
  // 0 = same as clean air, 100 = very dusty
  int range = max(1, DIRTY_VALUE - baseline);
  long dust = (long)(readSensor() - baseline) * 100 / range;
  return constrain(dust, 0, 100);
}

// ---------- robot jobs (return false when stopped) ----------
bool turnRight(long ms) {
  unsigned long start = millis();
  motors(HIGH, LOW, LOW, HIGH);
  bool ok = waitOrStop(ms);
  motors(LOW, LOW, LOW, LOW);
  turnedTime += millis() - start;
  return ok;
}

bool goHome() {
  // do the same moves in reverse
  state = "GOING_HOME";
  unsigned long start = millis();
  motors(LOW, HIGH, LOW, HIGH);           // backward
  bool ok = waitOrStop(drivenTime);
  motors(LOW, LOW, LOW, LOW);
  drivenTime = max(0L, drivenTime - (long)(millis() - start));
  if (!ok) return false;

  start = millis();
  motors(LOW, HIGH, HIGH, LOW);           // turn left
  ok = waitOrStop(turnedTime);
  motors(LOW, LOW, LOW, LOW);
  turnedTime = max(0L, turnedTime - (long)(millis() - start));
  return ok;
}

bool scanRoom() {
  // look in 8 directions, then face the dustiest one
  if (!goHome()) return false;
  state = "SCANNING";
  int highest = -1;
  int direction = 0;
  for (int i = 0; i < 8; i++) {
    if (!waitOrStop(500)) return false;   // let the air settle
    int dust = readDust();
    if (dust > highest) {
      highest = dust;
      direction = i;
    }
    if (!turnRight(TURN_TIME)) return false;
  }
  turnedTime = 0;                         // full circle, same as home direction
  if (direction > 0 && !turnRight((long)direction * TURN_TIME)) return false;
  sendReading(highest, "scan");
  return true;
}

bool cleanArea() {
  state = "CLEANING";
  unsigned long start = millis();
  digitalWrite(FAN, HIGH);
  motors(HIGH, LOW, HIGH, LOW);           // forward
  bool ok = waitOrStop(CLEAN_TIME);
  stopAll();
  drivenTime += millis() - start;
  if (!ok) return false;

  state = "VERIFYING";
  if (!waitOrStop(2000)) return false;
  sendReading(readDust(), "verify");
  return true;
}

void autoClean() {
  state = "SCANNING";
  digitalWrite(BUZZER, HIGH);
  bool ok = waitOrStop(1000);
  digitalWrite(BUZZER, LOW);
  if (ok && scanRoom() && cleanArea()) goHome();
}

void runCommand(String name) {
  if (name == "SCAN") scanRoom();
  if (name == "CLEAN") cleanArea();
  if (name == "HOME") goHome();
  if (name == "AUTO_CLEAN") autoClean();
  stopAll();
  state = "IDLE";
}

// ---------- start ----------
void setup() {
  Serial.begin(115200);
  int outputs[] = {LEFT_1, LEFT_2, RIGHT_1, RIGHT_2, FAN, BUZZER, SENSOR_LED};
  for (int pin : outputs) pinMode(pin, OUTPUT);
  stopAll();
  digitalWrite(SENSOR_LED, HIGH);

  // turn the robot on in clean air, this value is the baseline
  delay(1000);
  baseline = readSensor();
  Serial.println("Baseline: " + String(baseline));

  WiFi.mode(WIFI_STA);
  WiFi.setAutoReconnect(true);
  WiFi.begin(WIFI_NAME, WIFI_PASSWORD);
}

void loop() {
  if (millis() - lastSync >= 500) syncWebsite();

  if (command != "") {
    String name = command;
    command = "";
    runCommand(name);
  }

  if (!autoMode) checkNow = true;         // check at once when auto mode is turned on
  if (autoMode && command == "" && (checkNow || millis() - lastCheck >= CHECK_TIME)) {
    checkNow = false;
    lastCheck = millis();
    state = "CHECKING";
    sendReading(readDust(), "auto");
    state = "IDLE";
  }
  delay(5);
}
