# Dust Hunter - run this file to start the website
import os

import uvicorn
from fastapi import FastAPI
from fastapi.staticfiles import StaticFiles

# always work from this folder, so the paths below are found
os.chdir(os.path.dirname(os.path.abspath(__file__)))

from controllers import dashboard_controller, robot_controller
from models import database

database.create_tables()

app = FastAPI(title="Dust Hunter")


@app.get("/health")
async def health():
    return {"ok": True}


app.mount("/static", StaticFiles(directory="static"), name="static")
app.include_router(dashboard_controller.router)
app.include_router(robot_controller.router)

if __name__ == "__main__":
    # 0.0.0.0 lets the phone and the ESP32 open the website, not only this laptop
    uvicorn.run(app, host="0.0.0.0", port=8000, access_log=False)
