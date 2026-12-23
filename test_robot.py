# A pretend robot, to test the website without the ESP32.
# 1) python main.py   2) open another terminal: python test_robot.py
# It checks the air every 10 seconds (the real robot: every 5 minutes).
import base64
import random
import os
import time
import urllib.request

SERVER = "http://127.0.0.1:8000"
CHECK_TIME = 10
AUTH_USER = os.getenv("DASHBOARD_USER", "dusthunter")
AUTH_PASSWORD = os.getenv("DASHBOARD_PASSWORD", "change-this-password")
AUTH_HEADER = "Basic " + base64.b64encode(
    f"{AUTH_USER}:{AUTH_PASSWORD}".encode()
).decode()

state = "IDLE"
last_id = 0
first_sync = True
auto_mode = False
command = ""
dust = 20
last_check = 0


def sync():
    global last_id, first_sync, auto_mode, command
    left = max(0, int(CHECK_TIME - (time.time() - last_check)))
    url = f"{SERVER}/robot/sync?state={state}&command_id={last_id}&next_check={left}"
    try:
        request = urllib.request.Request(url, headers={"Authorization": AUTH_HEADER})
        answer = urllib.request.urlopen(request, timeout=2).read().decode()
    except OSError:
        print("website not found, trying again...")
        return
    new_id, name, auto = answer.split(",")
    auto_mode = auto == "1"
    if int(new_id) != last_id:
        last_id = int(new_id)
        if not first_sync:   # ignore an old command after a restart
            command = name
            print("command:", name)
    first_sync = False


def send_reading(type):
    print("reading:", dust, type)
    url = f"{SERVER}/robot/reading?dust={dust}&type={type}"
    try:
        request = urllib.request.Request(
            url, method="POST", headers={"Authorization": AUTH_HEADER}
        )
        urllib.request.urlopen(request, timeout=2)
    except OSError:
        print("reading not sent")


def work(new_state, seconds):
    # pretend to work, returns False when STOP is pressed
    global state
    state = new_state
    end = time.time() + seconds
    while time.time() < end:
        sync()
        if command == "STOP":
            return False
        time.sleep(0.5)
    return True


def run_command(name):
    global dust, state
    if name == "SCAN":
        if work("SCANNING", 5):
            send_reading("scan")
    if name == "CLEAN" or name == "AUTO_CLEAN":
        ok = True
        if name == "AUTO_CLEAN":
            ok = work("SCANNING", 5)
        if ok and work("CLEANING", 6):
            dust = random.randint(10, 20)
            if work("VERIFYING", 2):
                send_reading("verify")
                if name == "AUTO_CLEAN":
                    work("GOING_HOME", 4)
    if name == "HOME":
        work("GOING_HOME", 4)
    state = "IDLE"


while True:
    sync()
    if command:
        name = command
        command = ""
        run_command(name)
    if auto_mode and time.time() - last_check >= CHECK_TIME:
        last_check = time.time()
        dust = min(95, dust + random.randint(5, 18))   # the room gets dusty
        send_reading("auto")
    time.sleep(0.5)
