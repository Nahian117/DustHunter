import os
import secrets

from fastapi import Depends, HTTPException
from fastapi.security import HTTPBasic, HTTPBasicCredentials

security = HTTPBasic()
AUTH_USER = os.getenv("DASHBOARD_USER", "dusthunter")
AUTH_PASSWORD = os.getenv("DASHBOARD_PASSWORD", "change-this-password")


def require_auth(credentials: HTTPBasicCredentials = Depends(security)) -> None:
    user_ok = secrets.compare_digest(credentials.username, AUTH_USER)
    password_ok = secrets.compare_digest(credentials.password, AUTH_PASSWORD)
    if not (user_ok and password_ok):
        raise HTTPException(
            status_code=401,
            detail="Invalid username or password",
            headers={"WWW-Authenticate": "Basic"},
        )