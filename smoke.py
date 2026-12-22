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
    def call(path, method="GET", body=None):
        req = http.Request(base+path, body, method=method, headers={"X-CSRF-TOKEN":session["csrf"],"Content-Type":"application/json","Idempotency-Key":"test"})
        with opener.open(req) as response:
            return response.status, json.loads(response.read() or "null")
    return call

admin = client("organizer")
student = client("student")
peer = client("peer")
data = Path("fixtures/catalogue-v1.json").read_bytes()
assert admin("/api/v1/catalogue-imports","POST",data)[1]["added"] == 2
assert admin("/api/v1/catalogue-imports","POST",data)[1]["added"] == 0
items = student("/api/v1/workshops")[1]["items"]
assert len(items) == 2
path = "/api/v1/workshops/"+str(items[0]["id"])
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
compose("restart","app")
for _ in range(60):
    try:
        admin = client("organizer")
        student = client("student")
        break
    except OSError:
        time.sleep(1)
for _ in range(30):
    if admin("/ops/deliveries")[1][0].get("received"): break
    time.sleep(1)
else: raise AssertionError("no receipt")
assert admin("/ops/deliveries")[1][0]["attempts"] >= 2
compose("exec","-T","receiver","python","-c","import sqlite3; assert sqlite3.connect('/data/inbox.db').execute('select count(*) from inbox').fetchone()[0]==1")
for _ in range(2): assert student(cancel,"DELETE")[0] == 204
assert student(path)[1]["remaining"] == initial
print("Import, sessions, retry, access, receipt and cancellation passed")
