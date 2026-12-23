# CONTROLLER - requests that come from the phone / browser
# (all functions are async so they run one after another, never at the same time)
from typing import Literal

from fastapi import APIRouter, Depends, HTTPException, Query
from fastapi.responses import FileResponse

from models import database
from models import robot as robot_model
from models.robot import robot
from models.auth import require_auth

router = APIRouter(dependencies=[Depends(require_auth)])


@router.get("/")
async def show_dashboard():
    return FileResponse("views/dashboard.html")


@router.get("/api/status")
async def get_status():
    settings = database.get_settings()
    last = database.get_last_reading()
    if last:
        last["level"] = robot_model.get_level(last["dust"])

    return {
        "online": robot_model.is_online(),
        "busy": robot_model.is_busy(),
        "state": robot["state"],
        "next_check": robot["next_check"],
        "high_count": robot["high_count"],
        "alert": robot["alert"],
        "auto_mode": bool(settings["auto_mode"]),
        "threshold": settings["threshold"],
        "last_reading": last,
        "readings": database.get_graph_readings(),
    }


@router.post("/api/command")
async def send_command(name: Literal["SCAN", "CLEAN", "HOME", "STOP"]):
    error = robot_model.send_command(name)
    if error:
        raise HTTPException(status_code=409, detail=error)
    return {"ok": True}


@router.post("/api/auto")
async def set_auto_mode(on: bool):
    database.save_auto_mode(on)
    robot["high_count"] = 0
    return {"ok": True}


@router.post("/api/threshold")
async def set_threshold(value: int = Query(ge=10, le=90)):
    database.save_threshold(value)
    robot["high_count"] = 0
    return {"ok": True}


@router.post("/api/alert/dismiss")
async def dismiss_alert():
    robot["alert"] = ""
    return {"ok": True}
