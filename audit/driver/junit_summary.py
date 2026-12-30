"""Summarise JUnit XML as JSON."""
import glob, json, sys, xml.etree.ElementTree as E
out = {"tests": 0, "failures": 0, "errors": 0, "skipped": 0, "suites": {}}
for f in glob.glob(sys.argv[1] + "/*.xml"):
    r = E.parse(f).getroot()
    for k in ("tests", "failures", "errors", "skipped"):
        out[k] += int(r.get(k, 0))
    out["suites"][r.get("name")] = int(r.get("tests", 0))
print(json.dumps(out, indent=1))
