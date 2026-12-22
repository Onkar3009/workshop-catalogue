"""Exercise the real demo stack on localhost."""
import os, json, time, re, urllib.request as http, urllib.parse as url, http.cookiejar as cookies
from pathlib import Path

base = "http://localhost:8080"
def client(name):
    opener = http.build_opener(http.HTTPCookieProcessor(cookies.CookieJar()))
    page = opener.open(base+"/login").read().decode()
    token = re.search('name="_csrf"[^>]*value="([^"]+)"', page)[1]
    opener.open(base+"/login", url.urlencode(dict(username=name,password=os.environ["DEMO_PASSWORD"],_csrf=token)).encode())
    session = json.load(opener.open(base+"/session"))
    assert session["user"] == name
    def call(path, method="GET", body=None, key="test"):
        req = http.Request(base+path, body, method=method, headers={"X-CSRF-TOKEN":session["csrf"],"Content-Type":"application/json","Idempotency-Key":key})
        with opener.open(req, timeout=15) as response:
            return response.status, json.loads(response.read() or "null")
    return call

admin = client("organizer")
student = client("student")
peer = client("peer")
# Disposable CI database only. Give ROBO one seat for the HTTP race.
fixture = json.loads(Path("fixtures/catalogue-v1.json").read_bytes())
for row in fixture["workshops"]:
    if row["clubCode"] == "ROBO":
        row["capacity"] = 1
data = json.dumps(fixture).encode()
assert admin("/api/v1/catalogue-imports","POST",data)[1]["added"] == 2
assert admin("/api/v1/catalogue-imports","POST",data)[1]["added"] == 0
items = student("/api/v1/workshops")[1]["items"]
assert len(items) == 2
path = "/api/v1/workshops/"+str(next(w["id"] for w in items if w["club"]=="ART"))
initial = student(path)[1]["remaining"]
import subprocess
def compose(*args):
    subprocess.run(["docker","compose",*args], check=True)

compose("exec","-T","receiver","touch","/tmp/lose-reply")
status, booking = student(path+"/bookings","POST")
assert status == 201
assert student(path+"/bookings","POST")[1]["id"] == booking["id"]
assert student(path)[1]["remaining"] == initial-1
cancel = "/api/v1/bookings/"+str(booking["id"])
try:
    peer(cancel,"DELETE")
    raise AssertionError("wrong owner")
except http.HTTPError as e:
    assert e.code == 404
for _ in range(30):
    if admin("/ops/deliveries")[1][0].get("attempts"): break
    time.sleep(1)
else: raise AssertionError("delivery never started")
compose("restart","app")
for _ in range(60):
    try:
        admin = client("organizer")
        student = client("student")
        peer = client("peer")
        break
    except OSError:
        time.sleep(1)
else: raise AssertionError("app failed to restart")
assert student(path)[1]["remaining"] == initial-1
assert student(path+"/bookings","POST")[1]["id"] == booking["id"]
for _ in range(30):
    if admin("/ops/deliveries")[1][0].get("received"): break
    time.sleep(1)
else: raise AssertionError("no receipt")
event = admin("/ops/deliveries")[1][0]
assert event["attempts"] >= 2 and event["id"] == booking["id"]
print("Lost acknowledgement recovered:", event)
compose("exec","-T","receiver","python","-c","import sqlite3; assert sqlite3.connect('/data/inbox.db').execute('select count(*) from inbox').fetchone()[0]==1")
for _ in range(2): assert student(cancel,"DELETE")[0] == 204
assert student(path)[1]["remaining"] == initial
print("Import, sessions, retry, access, receipt and cancellation passed")

# Keep the receiver offline until the retry budget is exhausted.
from concurrent.futures import ThreadPoolExecutor
from threading import Barrier

race = "/api/v1/workshops/" + str(next(w["id"] for w in items if w["club"] == "ROBO"))
assert student(race)[1]["remaining"] == 1
start = Barrier(2)

def compete(caller):
    start.wait(timeout=10)
    try:
        return caller(race+"/bookings", "POST", key="race")
    except http.HTTPError as error:
        if error.code != 409:
            raise
        return 409, None

def wait_event(identifier, condition, seconds=90):
    deadline = time.monotonic() + seconds
    event = None
    while time.monotonic() < deadline:
        event = next((e for e in admin("/ops/deliveries")[1] if e["id"] == identifier), None)
        if event and condition(event):
            print("Delivery checkpoint:", event)
            return event
        time.sleep(0.5)
    raise AssertionError(("Delivery timeout", event))

compose("stop", "receiver")
try:
    with ThreadPoolExecutor(max_workers=2) as pool:
        results = list(pool.map(compete, [student, peer]))
    codes = [code for code, _ in results]
    print("Last-seat HTTP responses:", codes)
    assert sorted(codes) == [201, 409]
    winner = codes.index(201)
    identifier = results[winner][1]["id"]
    assert student(race)[1]["remaining"] == 0
    before = wait_event(identifier, lambda e: e["status"] == "pending" and e["attempts"] == 1)
    assert not before.get("received")
    compose("restart", "app")
    for _ in range(60):
        try:
            admin = client("organizer")
            student = client("student")
            peer = client("peer")
            break
        except OSError:
            time.sleep(1)
    else:
        raise AssertionError("App unavailable after restart")
    owner = [student, peer][winner]
    assert owner(race)[1]["remaining"] == 0
    assert owner(race+"/bookings", "POST", key="race")[1]["id"] == identifier
    dead = wait_event(identifier, lambda e: e["status"] == "dead")
    assert dead["attempts"] == 4 and not dead.get("received")
finally:
    compose("start", "receiver")

replay = "/ops/replay/" + str(identifier)
assert admin(replay, "POST")[1] == 1
delivered = wait_event(identifier, lambda e: e["status"] == "delivered" and e.get("received"))
assert delivered["attempts"] > 4
assert admin(replay, "POST")[1] == 0
assert owner("/api/v1/bookings/"+str(identifier), "DELETE")[0] == 204
assert owner(race)[1]["remaining"] == 1
print("Race, pending restart, retry exhaustion, replay and seat restoration passed")
