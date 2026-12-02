"""E2E düşünce yalnızca düşen testlerin logcat bölümünü yazdırır (TestRunner started/failed işaretleri arası)."""
import re
import sys

lines = open(sys.argv[1], errors="replace").read().splitlines()
current, buf, failed = None, [], set()
for line in lines:
    if "TestRunner" in line and "failed:" in line:
        m = re.search(r"failed: (\S+)", line)
        if m:
            failed.add(m.group(1))
sections = {}
for line in lines:
    m = re.search(r"TestRunner.*started: (\S+)", line)
    if m:
        current, buf = m.group(1), []
    if current:
        buf.append(line)
    m = re.search(r"TestRunner.*finished: (\S+)", line)
    if m and current:
        sections[current] = buf
        current = None
focus = open(sys.argv[2], errors="replace").read().splitlines() if len(sys.argv) > 2 else []
print(f"--- logcat: {len(failed)} düşen test ---")
for name in sorted(failed):
    print(f"===== {name} =====")
    section = sections.get(name, [])
    for line in section[-400:]:
        print(line)
    # Test süresince odaktaki pencere (her saniye; "MM-DD HH:MM:SS FOCUS mCurrentFocus=...")
    if section and focus:
        start, end = section[0][:14], section[-1][:14]
        print(f"--- odaktaki pencere {start} - {end} ---")
        last = None
        for line in focus:
            stamp = line[:14]
            if start <= stamp <= end and line[15:] != last:
                print(line)
                last = line[15:]
