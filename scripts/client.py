import os
import requests

BASE = "http://127.0.0.1:" + os.getenv("FRONTEND_PORT", "5173") + "/api/v1"


def login(name):
    session = requests.Session()
    token = session.get(BASE + "/auth/csrf", timeout=10).json()
    session.headers[token["headerName"]] = token["token"]
    response = session.post(BASE + "/auth/login", timeout=15,
                            json={"loginId": name, "password": "RepairDemo27!"})
    response.raise_for_status()
    session.identity = response.json()
    return session
