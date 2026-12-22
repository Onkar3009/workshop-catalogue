"""Compare the same public detail endpoint with one sequential localhost client."""
import json, statistics, time, urllib.request as http, sys

base = "http://localhost:8080/api/v1/workshops"
with http.urlopen(base) as response:
    identifier = json.load(response)["items"][0]["id"]
samples = []
for i in range(220):
    start = time.perf_counter()
    with http.urlopen(f"{base}/{identifier}", timeout=5) as result:
        assert "remaining" in json.load(result)
    if i >= 20:
        samples.append((time.perf_counter()-start)*1000)
print("BENCH", sys.argv[1], "requests", len(samples), "median_ms", round(statistics.median(samples),3),
      "p95_ms", round(sorted(samples)[189],3), "req_per_sec", round(1000/statistics.mean(samples),1))
with open(sys.argv[1]+".csv","w") as output:
    output.write("milliseconds\\n".replace("\\n","\n"))
    for elapsed in samples:
        print(elapsed,file=output)
