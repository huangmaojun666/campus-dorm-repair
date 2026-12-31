from concurrent.futures import ThreadPoolExecutor
from math import ceil
from threading import Barrier
from time import perf_counter
import requests
from client import BASE, login

users = 30
start = Barrier(users, timeout=60)


def run(i):
    with login("load" + str(i)) as session:
        paths = ["/work-orders?page=1&size=20", "/work-orders/LOAD-" + str(i)]
        start.wait()
        warm = perf_counter() + 60
        measured = [[], []]
        while perf_counter() < warm + 300:
            for kind, path in enumerate(paths):
                before = perf_counter()
                try:
                    response = session.get(BASE + path, timeout=10)
                    body = response.json()
                    valid = response.status_code == 200 and (
                        body.get("orderNo") == "LOAD-" + str(i) if kind else len(body.get("items", [])) == 20)
                except (requests.RequestException, ValueError):
                    valid = False
                elapsed = perf_counter() - before
                if warm <= before < warm + 300:
                    measured[kind].append((elapsed, valid))
        return measured


if __name__ == "__main__":
    with ThreadPoolExecutor(users) as pool:
        results = list(pool.map(run, range(1, users + 1)))
    passed = True
    for k, name in enumerate(["list", "detail"]):
        samples = sorted(sample for result in results for sample in result[k])
        count = len(samples)
        p95 = samples[ceil(.95 * count) - 1][0]
        errors = sum(not ok for _, ok in samples)
        print(name, count, f"P95={p95*1000:.2f}ms", errors, f"failed={errors/count:.3%}")
        passed &= p95 <= 2 and errors / count < .01
    raise SystemExit(0 if passed else 1)
