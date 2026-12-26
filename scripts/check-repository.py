"""Local heuristic checks; no file contents or candidate secrets are printed."""
import pathlib
import re
import subprocess

root = pathlib.Path(__file__).resolve().parents[1]
files = subprocess.check_output(["git", "-c", f"safe.directory={root.as_posix()}", "ls-files", "-z"], cwd=root).decode().split("\0")
patterns = [re.compile(rb"-----BEGIN (?:RSA |EC |OPENSSH )?PRIVATE KEY-----"),
            re.compile(rb"\bgh[pousr]_[A-Za-z0-9]{30,}\b"), re.compile(rb"\bAKIA[A-Z0-9]{16}\b")]
failed = []
for name in filter(None, files):
    path = root / name
    if name.startswith((".local/", "node_modules/")) or name == ".env":
        failed.append((name, "private/generated file tracked"))
    if not path.is_file():
        continue
    data = path.read_bytes()
    if any(pattern.search(data) for pattern in patterns):
        failed.append((name, "credential-like content"))
    if b"C:\\Users\\" in data or b"E:\\FinLedger\\.local" in data:
        failed.append((name, "private workstation path"))
if failed:
    for name, reason in failed:
        print(f"FAIL {name}: {reason}")
    raise SystemExit(1)
print(f"PASS tracked-file privacy and credential-pattern checks ({len(files)-1} files); heuristic, not a security certification")
