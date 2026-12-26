"""Query the public OSV database for resolved Maven coordinates (no API key)."""
import json
import pathlib
import re
import sys
import urllib.request

source = pathlib.Path(sys.argv[1]).read_text(encoding="utf-8")
packages = []
for line in source.splitlines():
    match = re.match(r"\s+([\w.-]+):([\w.-]+):jar:([\w.+-]+):(compile|runtime|test)\b", line)
    if match:
        group, artifact, version, scope = match.groups()
        packages.append({"name": f"{group}:{artifact}", "version": version, "scope": scope})
if not packages:
    raise SystemExit("No Maven coordinates found; dependency scan cannot pass")
query = {"queries": [{"package": {"ecosystem": "Maven", "name": item["name"]}, "version": item["version"]} for item in packages]}
request = urllib.request.Request("https://api.osv.dev/v1/querybatch", data=json.dumps(query).encode(), headers={"Content-Type": "application/json"})
with urllib.request.urlopen(request, timeout=60) as response:
    result = json.load(response)
findings = [{**package, "advisories": [v["id"] for v in entry.get("vulns", [])]} for package, entry in zip(packages, result["results"], strict=True) if entry.get("vulns")]
report = {"source": "OSV querybatch", "packageCount": len(packages), "findings": findings}
pathlib.Path(sys.argv[2]).write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
print(json.dumps(report, indent=2))
if findings:
    raise SystemExit(1)
