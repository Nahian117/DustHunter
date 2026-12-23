# MODEL - what the robot is doing right now, and the rules of the robot
import time

from models import database

OFFLINE_AFTER = 5       # seconds without a message from the ESP32
HIGH_READINGS_NEEDED = 3  # high readings in a row before auto cleaning

# live values, kept in memory only
robot = {
    "state": "IDLE",
    "last_seen": 0,
    "last_command_id": 0,   # last command the robot told us it received
    "next_check": 0,        # seconds until the next auto check
    "high_count": 0,        # how many high readings in a row
    "alert": "",
}


def is_online():
    return time.time() - robot["last_seen"] < OFFLINE_AFTER


def is_waiting():
    # True when a command was saved but the robot did not take it yet
    return database.get_last_command()["id"] != robot["last_command_id"]


def is_busy():
    return robot["state"] != "IDLE" or is_waiting()


def get_level(dust):
    if dust <= 25:
        return "GOOD"
    if dust <= 50:
        return "MODERATE"
    if dust <= 75:
        return "POOR"
    return "VERY POOR"


def send_command(name):
    # returns an error message, or "" when the command is accepted
    if name == "STOP":
        # STOP is always allowed
        robot["high_count"] = 0
        database.add_command("STOP")
        return ""

    if not is_online():
        return "Robot is offline. Check its power and Wi-Fi."
    if is_busy():
        return "Robot is busy. Only STOP works now."

    database.add_command(name)
    return ""


def save_reading(dust, type):
    database.add_reading(dust, type)
    settings = database.get_settings()
    threshold = settings["threshold"]

    # the reading taken after cleaning tells us if the cleaning worked
    if type == "verify":
        robot["high_count"] = 0
        if dust <= threshold:
            robot["alert"] = ""
        else:
            robot["alert"] = f"Cleaned, but dust is still high ({dust})."
        return

    # only auto readings can start the automatic cleaning
    if type != "auto" or not settings["auto_mode"]:
        return

    if dust > threshold:
        robot["high_count"] += 1
    else:
        robot["high_count"] = 0

    # do not replace a command that is still waiting (it can be a STOP)
    if robot["high_count"] >= HIGH_READINGS_NEEDED and not is_waiting():
        robot["high_count"] = 0
        robot["alert"] = f"Dust is high ({dust}). Automatic cleaning started."
        database.add_command("AUTO_CLEAN")
