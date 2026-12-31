"""Run against an isolated Compose database after demo.sql."""
from base64 import b64decode
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timedelta, timezone
from uuid import uuid4
import requests
from client import BASE, login

PNG = b64decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=")
orders = "/work-orders"
now = datetime.now(timezone.utc)
visit = dict(startAt=(now + timedelta(hours=1)).isoformat(),
             endAt=(now + timedelta(hours=2)).isoformat(), attendanceRequirement="请留人")
transfer = dict(externalRecipient="物业", transferredAt=now.isoformat())


def call(user, path, payload=None, expected=(200, 201), **kwargs):
    method = "POST" if payload is not None or "files" in kwargs else "GET"
    response = user.request(method, BASE + path, json=payload, timeout=15, **kwargs)
    assert response.status_code in expected, (path, response.status_code, response.text[:300])
    if response.headers.get("Content-Type", "").startswith("image/"):
        return response.content
    return response.json() if response.content else None


def upload(user, purpose, data=PNG, expected=(201,)):
    return call(user, "/attachments", files={"file": ("test.png", data, "image/png")},
                data={"purpose": purpose}, expected=expected)


def check_sessions():
    assert requests.post(BASE + "/auth/login", json={}, timeout=10).status_code == 403
    for name in ("disabled", "unknown", "student"):
        with requests.Session() as client:
            token = call(client, "/auth/csrf")
            client.headers[token["headerName"]] = token["token"]
            password = "wrong" if name == "student" else "RepairDemo27!"
            error = call(client, "/auth/login", dict(loginId=name, password=password), (401,))
            assert error["code"] == "UNAUTHENTICATED"
    user = login("student")
    assert call(user, "/auth/session") == user.identity
    assert requests.post(BASE + "/auth/logout", cookies=user.cookies, timeout=10).status_code == 403
    cookies = user.cookies.copy()
    call(user, "/auth/logout", {}, (204,))
    assert requests.get(BASE + "/auth/session", cookies=cookies, timeout=10).status_code == 401


def main():
    check_sessions()
    student, other, admin, outside, worker, second = map(login,
        ["student", "other", "admin", "admin2", "worker", "worker2"])
    call(student, "/buildings", expected=(403,))
    call(worker, "/accounts/repair-workers", expected=(403,))
    call(student, "/accounts/reporters?query=student", expected=(403,))
    upload(student, "RESULT_PHOTO", expected=(403,))
    upload(worker, "FAULT_PHOTO", expected=(403,))
    building, = call(admin, "/buildings")["items"]
    locations = "/buildings/" + building["buildingId"] + "/locations"
    call(outside, locations, expected=(403, 404))
    place = call(admin, locations)["items"][0]["locationId"]
    assert call(admin, "/accounts/reporters?query=student")["items"] == [
        dict(accountId=student.identity["accountId"], loginId="student")]
    assert len(call(admin, "/accounts/repair-workers")["items"]) == 2
    upload(student, "FAULT_PHOTO", PNG[:12], (400,))
    upload(student, "FAULT_PHOTO", PNG + bytes(5242880), (413,))
    ref = upload(student, "FAULT_PHOTO")["uploadRef"]
    report = dict(submissionKey=str(uuid4()), locationId=place, category="其他",
                  description="门锁损坏", photoRefs=[ref])
    call(other, orders, report, (400,))
    call(student, orders, dict(report, photoRefs=[ref, ref]), (400,))
    created = call(student, orders, report, (201,))
    assert call(student, orders, report, (200,))["orderNo"] == created["orderNo"]
    call(student, orders, dict(report, photoRefs=[]), (409,))
    call(student, orders, dict(report, submissionKey=str(uuid4())), (400,))
    path = orders + "/" + created["orderNo"]
    photo = "/attachments/" + call(student, path)["attachments"][0]["attachmentId"]
    assert call(admin, photo) == PNG
    for user in (other, outside, worker):
        call(user, photo, expected=(403, 404))
    call(outside, path + "/intake", dict(expectedVersion=0), (403, 404))
    call(admin, path + "/request-supplement", dict(expectedVersion=0, requestedInformation="详细位置"))
    call(student, path + "/supplements", dict(expectedVersion=1, supplementalInformation="东侧"))
    call(admin, path + "/intake", dict(expectedVersion=2))
    first = path + "/rounds/1/"
    dispatch = dict(workerId=worker.identity["accountId"], visit=visit)
    call(admin, first + "dispatch", dict(dispatch, expectedVersion=3))
    call(worker, path)
    call(worker, photo, expected=(404,))
    call(admin, first + "reassignment", dict(expectedVersion=4, path="INTERNAL",
         workerId=second.identity["accountId"], reason="换班"))
    call(worker, path, expected=(404,))
    call(worker, first + "claim", dict(expectedVersion=5), (403, 404))
    call(second, first + "claim", dict(expectedVersion=5))
    result = upload(second, "RESULT_PHOTO")["uploadRef"]
    wrong = upload(worker, "RESULT_PHOTO")["uploadRef"]
    call(second, first + "completion", dict(expectedVersion=6, repairResult="修复", photoRefs=[wrong]), (400,))
    assert call(student, path)["status"] == "IN_REPAIR"
    call(second, first + "completion", dict(expectedVersion=6, repairResult="修复", photoRefs=[result]))
    picture, = call(student, first + "result")["photos"]
    assert call(student, "/attachments/" + picture["attachmentId"]) == PNG
    call(student, first + "acceptance", dict(expectedVersion=7, outcome="FIXED"))
    assert call(student, path)["status"] == "CLOSED"
    recurrent = call(student, orders, dict(report, submissionKey=str(uuid4()), photoRefs=[],
                     originalOrderNo=created["orderNo"]))
    assert recurrent["status"] == "PENDING_INTAKE"
    print("closed", path, "recurrent", recurrent["orderNo"])

    proxy = call(admin, orders + "/on-behalf", dict(reporterId=student.identity["accountId"],
                 locationId=place, source="OFFLINE", description="水管漏水"))
    external = orders + "/" + proxy["orderNo"]
    call(admin, external + "/intake", dict(expectedVersion=0))
    base = external + "/rounds/1/"
    call(admin, base + "external-transfer", dict(transfer, expectedVersion=1))
    call(admin, base + "external-schedule", dict(visit=visit, expectedVersion=2))
    call(admin, base + "external-start", dict(startedAt=now.isoformat(), expectedVersion=3))
    call(admin, base + "completion", dict(expectedVersion=4, repairResult="更换管道", photoRefs=[result]), (400,))
    call(admin, base + "completion", dict(expectedVersion=4, repairResult="更换管道"))
    call(student, base + "acceptance", dict(expectedVersion=5, outcome="NOT_FIXED", reason="仍漏水"))
    detail = call(student, external)
    assert detail["status"] == "PENDING_REWORK" and detail["roundNo"] == 2
    print("rework", external)

    race = orders + "/" + recurrent["orderNo"]
    call(admin, race + "/intake", dict(expectedVersion=0))
    with ThreadPoolExecutor(2) as pool:
        futures = [pool.submit(user.post, BASE + race + "/rounds/1/" + action,
                              json=dict(body, expectedVersion=1), timeout=10)
                   for user, action, body in [(admin, "dispatch", dispatch),
                                              (login("admin"), "external-transfer", transfer)]]
        codes = sorted(f.result().status_code for f in futures)
        assert codes == [201, 409], codes
    for order in (path, external, race):
        audit = call(admin, order)
        assert len(audit["timeline"]) == audit["version"] + 1
        print(order, audit["status"], [row["operationType"] for row in audit["timeline"]])


if __name__ == "__main__":
    main()
