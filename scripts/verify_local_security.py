"""Read-only repository and local Compose security checks.

This is a bounded safety checklist, not a vulnerability scanner. It never reads
untracked environment files or prints matching credentials, container environment
variables, or raw docker inspect output.
"""

from __future__ import annotations

import argparse
import json
import os
from pathlib import Path, PurePosixPath
import re
import subprocess
import sys
from collections.abc import Mapping

ROOT = Path(__file__).resolve().parents[1]
MAX_TEXT_BYTES = 5 * 1024 * 1024

REQUIRED_IGNORES = (
    ".env",
    ".env.monitoring",
    "backend/build/classes/example.class",
    "frontend/node_modules/example/index.js",
    "ml-service/.venv/bin/python",
    "ml-service/data/generated/train.csv",
    "ml-service/models/isolation_forest/estimator.joblib",
    "ml-service/models/isolation_forest/metadata.json",
)

SECRET_PATTERNS = {
    "GitHub token": re.compile(rb"(?<![A-Za-z0-9_])gh[pousr]_[A-Za-z0-9]{36,255}(?![A-Za-z0-9_])"),
    "GitHub fine-grained token": re.compile(rb"(?<![A-Za-z0-9_])github_pat_[A-Za-z0-9_]{50,255}(?![A-Za-z0-9_])"),
    "AWS access key ID": re.compile(rb"(?<![A-Z0-9])(?:AKIA|ASIA)[A-Z0-9]{16}(?![A-Z0-9])"),
    "Private key header": re.compile(rb"-----BEGIN (?:[A-Z0-9]+ )*PRIVATE KEY-----"),
    "Slack token": re.compile(rb"(?<![A-Za-z0-9_-])xox[baprs]-[A-Za-z0-9-]{20,200}(?![A-Za-z0-9_-])"),
}

COMPOSE = (
    "docker", "compose",
    "-f", "docker-compose.yml",
    "-f", "docker-compose.app.yml",
    "-f", "docker-compose.monitoring.yml",
    "-f", "docker-compose.app-monitoring.yml",
)

EXPECTED_PORTS = {
    "postgres": "5432/tcp",
    "ml-service": "8000/tcp",
    "backend": "8080/tcp",
    "frontend": "8080/tcp",
    "prometheus": "9090/tcp",
    "grafana": "3000/tcp",
}
APP_SERVICES = {"backend", "ml-service", "frontend"}
LOOPBACK = {"127.0.0.1", "::1"}

# Select only relevant Docker fields. In particular, exclude .Config.Env and
# health-check command output from this inspection.
INSPECT_FORMAT = (
    '{"state":{{json .State.Status}},'
    '"ports":{{json .NetworkSettings.Ports}},'
    '"privileged":{{json .HostConfig.Privileged}},'
    '"networkMode":{{json .HostConfig.NetworkMode}},'
    '"pidMode":{{json .HostConfig.PidMode}},'
    '"securityOpts":{{json .HostConfig.SecurityOpt}},'
    '"capDrop":{{json .HostConfig.CapDrop}},'
    '"capAdd":{{json .HostConfig.CapAdd}},'
    '"mounts":{{json .Mounts}},'
    '"networks":{{json .NetworkSettings.Networks}}}'
)


class VerificationError(RuntimeError):
    """An observation could not be made safely."""


def command(args: tuple[str, ...], root: Path = ROOT) -> bytes:
    try:
        result = subprocess.run(
            args, cwd=root, stdout=subprocess.PIPE, stderr=subprocess.PIPE,
            check=False, timeout=30,
        )
    except (OSError, subprocess.TimeoutExpired) as exc:
        raise VerificationError(f"Unable to run {args[0]}") from exc
    if result.returncode != 0:
        # Avoid returning stderr or full command lines: they may contain secrets.
        raise VerificationError(f"{args[0]} exited with status {result.returncode}")
    return result.stdout


def forbidden_path(path: str) -> str | None:
    name = PurePosixPath(path).name.lower()
    parts = PurePosixPath(path).parts
    if name == ".env" or (
        name.startswith(".env.") and not name.endswith((".example", ".sample", ".template"))
    ):
        return "local environment file"
    if any(part in {".venv", "venv", "node_modules", "__pycache__"} for part in parts):
        return "generated dependency/cache directory"
    if name.endswith((".joblib", ".pkl", ".pickle", ".onnx", ".pem", ".key", ".jks", ".p12", ".pfx")):
        return "serialized model or private key material"
    if path.startswith("ml-service/data/generated/"):
        return None if name == ".gitignore" else "generated training dataset"
    if path.startswith("ml-service/models/"):
        return None if name in {".gitignore", ".gitkeep", "readme.md"} else "generated model directory"
    return None


def secret_findings(data: bytes) -> list[tuple[str, int]]:
    """Return signature names and line numbers only, never matched strings."""
    findings: list[tuple[str, int]] = []
    for name, pattern in SECRET_PATTERNS.items():
        for match in pattern.finditer(data):
            findings.append((name, data.count(b"\n", 0, match.start()) + 1))
    return sorted(findings, key=lambda finding: (finding[1], finding[0]))


def repository_issues(root: Path = ROOT) -> tuple[list[str], int, int]:
    issues: list[str] = []
    scanned = 0
    skipped = 0
    # git ls-files --stage examines the index, including newly staged files.
    # Only Git blobs are read; untracked local secrets are never opened.
    entries = command(("git", "ls-files", "--stage", "-z"), root)
    for entry in entries.split(b"\0"):
        if not entry:
            continue
        header, raw_path = entry.split(b"\t", 1)
        mode, oid, stage = header.decode("ascii").split()
        path = os.fsdecode(raw_path)
        if stage != "0":
            issues.append(f"Unresolved index entry: {path!r}")
            continue
        reason = forbidden_path(path)
        if reason:
            issues.append(f"Tracked {reason}: {path!r}")
            continue
        if mode == "160000":  # Git submodule, not a blob.
            skipped += 1
            continue
        size = int(command(("git", "cat-file", "-s", oid), root))
        if size > MAX_TEXT_BYTES:
            skipped += 1
            continue
        blob = command(("git", "cat-file", "blob", oid), root)
        if b"\0" in blob:
            skipped += 1
            continue
        scanned += 1
        for signature, line in secret_findings(blob):
            issues.append(f"Potential {signature} in {path!r}, line {line} (value withheld)")

    for path in REQUIRED_IGNORES:
        result = subprocess.run(
            ("git", "check-ignore", "--no-index", "--quiet", "--", path),
            cwd=root, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
            check=False, timeout=30,
        )
        if result.returncode != 0:
            issues.append(f"Required ignore rule not effective: {path!r}")

    result = subprocess.run(
        ("git", "check-ignore", "--no-index", "--quiet", "--", ".env.example"),
        cwd=root, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
        check=False, timeout=30,
    )
    if result.returncode != 1:
        issues.append("The version-controlled .env.example should not be ignored.")
    return issues, scanned, skipped


def container_issues(service: str, info: Mapping, uid: str | None = None) -> list[str]:
    issues: list[str] = []

    def fail(message: str) -> None:
        issues.append(f"{service}: {message}")

    if info.get("state") != "running":
        fail("container is not running")
    if info.get("privileged") is not False:
        fail("privileged mode is enabled or cannot be verified")
    if info.get("networkMode") == "host" or info.get("pidMode") == "host":
        fail("host network or PID namespace is enabled")

    ports = info.get("ports") or {}
    expected = EXPECTED_PORTS[service]
    if not ports.get(expected):
        fail(f"expected loopback publication missing for {expected}")
    for port, bindings in ports.items():
        for binding in bindings or []:
            if binding.get("HostIp") not in LOOPBACK:
                fail(f"non-loopback host binding for {port}")
            if port != expected:
                fail(f"unexpected published container port {port}")

    mounts = info.get("mounts") or []
    for mount in mounts:
        source = str(mount.get("Source", ""))
        destination = str(mount.get("Destination", ""))
        if source == "/" or destination == "/" or any(
            path.rstrip("/").endswith(("/docker.sock", "/containerd.sock"))
            for path in (source, destination)
        ):
            fail("host root or container-runtime socket mount detected")

    if service in APP_SERVICES:
        if uid is None or not uid.isdecimal() or int(uid) == 0:
            fail("non-root runtime UID could not be verified")
        opts = {str(value).lower() for value in (info.get("securityOpts") or [])}
        if not opts.intersection({"no-new-privileges:true", "no-new-privileges=true", "no-new-privileges"}):
            fail("no-new-privileges is not enabled")
        if "ALL" not in {str(value).upper() for value in (info.get("capDrop") or [])}:
            fail("all Linux capabilities are not dropped")
        if info.get("capAdd"):
            fail("additional Linux capabilities are granted")

    if service == "ml-service":
        matching = [m for m in mounts if m.get("Destination") == "/models/isolation_forest"]
        if len(matching) != 1 or matching[0].get("Type") != "bind" or matching[0].get("RW") is not False:
            fail("the trusted ML model directory must have one read-only bind mount")
    return issues


def network_issues(containers: Mapping[str, Mapping]) -> list[str]:
    networks = {
        service: set(info.get("networks") or {}) for service, info in containers.items()
    }
    issues = []
    for service in ("postgres", "ml-service", "frontend", "prometheus"):
        if not networks["backend"].intersection(networks[service]):
            issues.append(f"backend and {service}: expected shared Docker network missing")
    if not networks["prometheus"].intersection(networks["grafana"]):
        issues.append("prometheus and grafana: monitoring network missing")
    for service in ("postgres", "ml-service", "frontend"):
        if networks[service].intersection(networks["prometheus"]):
            issues.append(f"{service}: unexpectedly shares the monitoring network")
    return issues


def deployment_issues(root: Path = ROOT) -> list[str]:
    command(COMPOSE + ("config", "--quiet"), root)
    issues: list[str] = []
    containers: dict[str, Mapping] = {}
    for service in EXPECTED_PORTS:
        cid = command(COMPOSE + ("ps", "-q", service), root).decode().strip()
        if not cid or len(cid.splitlines()) != 1:
            raise VerificationError(f"Expected one running container for {service}")
        raw = command(("docker", "inspect", "--format", INSPECT_FORMAT, cid), root)
        info = json.loads(raw)
        containers[service] = info
        uid = None
        if service in APP_SERVICES:
            uid = command(COMPOSE + ("exec", "-T", service, "id", "-u"), root).decode().strip()
        problems = container_issues(service, info, uid)
        issues.extend(problems)
        if not problems:
            print(f"PASS: {service} runtime safeguards")
    problems = network_issues(containers)
    issues.extend(problems)
    if not problems:
        print("PASS: application and monitoring network separation")
    return issues


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--repository-only", action="store_true", help="skip Docker runtime checks")
    args = parser.parse_args()
    try:
        print("[1/2] Checking tracked paths, ignore rules and token signatures")
        issues, scanned, skipped = repository_issues()
        print(f"Scanned {scanned} tracked text blobs; skipped {skipped} binary/large/submodule blobs.")
        if not issues:
            print("PASS: repository safety checklist")
        if not args.repository_only:
            print("[2/2] Checking running application and monitoring containers")
            issues.extend(deployment_issues())
        else:
            print("[2/2] Docker checks skipped by request")
    except (VerificationError, OSError, ValueError, subprocess.TimeoutExpired) as exc:
        # Validation errors are sanitized; avoid leaking raw Docker or Git output.
        message = str(exc) if isinstance(exc, VerificationError) else type(exc).__name__
        print(f"ERROR: verification could not complete ({message}).", file=sys.stderr)
        return 1

    if issues:
        for issue in issues:
            print(f"FAIL: {issue}", file=sys.stderr)
        print(f"FAILED: {len(issues)} checklist finding(s).", file=sys.stderr)
        return 1
    print("SUCCESS: selected local security checks passed.")
    print("Scope: current Git index and selected runtime safeguards; not a full security audit.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
