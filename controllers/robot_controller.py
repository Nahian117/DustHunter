# CONTROLLER - requests that come from the ESP32
import time
from typing import Literal

from fastapi import APIRouter, Depends, Query
from fastapi.responses import PlainTextResponse

from models import database
from models import robot as robot_model
from models.robot import robot
from models.auth import require_auth

router = APIRouter(dependencies=[Depends(require_auth)])


# The ESP32 calls this 2 times every second.
# It tells us what it is doing, and we answer with the newest command.
# The answer is simple text:  command_id,command,auto_mode   example: 7,CLEAN,1
@router.get("/robot/sync")
async def sync(state: str, command_id: int, next_check: int = 0):
    robot["state"] = state
    robot["last_command_id"] = command_id
    robot["next_check"] = next_check
    robot["last_seen"] = time.time()

    command = database.get_last_command()
    auto_mode = database.get_settings()["auto_mode"]
    return PlainTextResponse(f"{command['id']},{command['name']},{auto_mode}")


# The ESP32 sends the dust index here (0 = clean air, 100 = very dusty).
# type: auto = 5 minute check, scan = while scanning, verify = after cleaning
@router.post("/robot/reading")
async def add_reading(type: Literal["auto", "scan", "verify"], dust: int = Query(ge=0, le=100)):
    robot["last_seen"] = time.time()
    robot_model.save_reading(dust, type)
    return PlainTextResponse("OK")
