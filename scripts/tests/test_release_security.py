import copy
from pathlib import Path
import subprocess
import tempfile
import unittest

from scripts.verify_local_security import (
    EXPECTED_PORTS,
    REQUIRED_IGNORES,
    container_issues,
    forbidden_path,
    network_issues,
    repository_issues,
    secret_findings,
)


def healthy_container(service):
    return {
        "state": "running",
        "privileged": False,
        "networkMode": "default",
        "pidMode": "",
        "ports": {
            EXPECTED_PORTS[service]: [{"HostIp": "127.0.0.1", "HostPort": "12345"}],
            "80/tcp": None,
        },
        "securityOpts": ["no-new-privileges:true"],
        "capDrop": ["ALL"],
        "mounts": (
            [{"Type": "bind", "Destination": "/models/isolation_forest", "Source": "/local/model", "RW": False}]
            if service == "ml-service"
            else []
        ),
        "networks": {"default": {}},
    }


class RepositorySecurityTests(unittest.TestCase):
    def test_local_files_and_generated_artifacts_are_forbidden(self):
        for path in (
            ".env", ".env.monitoring", "backend/.env.local",
            "ml-service/.venv/bin/python", "frontend/node_modules/pkg/index.js",
            "ml-service/data/generated/train.csv",
            "ml-service/models/isolation_forest/metadata.json",
            "some-model.joblib", "private.key",
        ):
            with self.subTest(path=path):
                self.assertIsNotNone(forbidden_path(path))

    def test_examples_and_source_files_are_allowed(self):
        for path in (
            ".env.example", ".env.monitoring.example",
            "ml-service/data/generated/.gitignore", "ml-service/models/.gitignore",
            "ml-service/app/model_api.py", "backend/src/main/java/LogEvent.java",
        ):
            with self.subTest(path=path):
                self.assertIsNone(forbidden_path(path))

    def test_signature_findings_return_only_name_and_line_number(self):
        token = b"ghp_" + b"A" * 36
        private = b"-----BEGIN " + b"PRIVATE KEY-----"
        results = secret_findings(b"ordinary text\n" + token + b"\n" + private)
        self.assertEqual(results, [("GitHub token", 2), ("Private key header", 3)])
        self.assertNotIn(token.decode(), repr(results))

    def test_example_placeholder_does_not_match(self):
        self.assertEqual(secret_findings(b"POSTGRES_PASSWORD=replace_with_local_password\nGHCR_TOKEN=example"), [])

    def test_repository_reads_index_not_untracked_secret_file(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)

            def git(*args):
                subprocess.run(("git", *args), cwd=root, check=True, capture_output=True)

            git("init", "-q")
            (root / ".gitignore").write_text("\n".join(REQUIRED_IGNORES) + "\n", encoding="utf-8")
            (root / ".env.example").write_text("POSTGRES_PASSWORD=example\n", encoding="utf-8")
            (root / ".env").write_bytes(b"ghp_" + b"A" * 36)
            (root / "app.txt").write_text("safe staged content\n", encoding="utf-8")
            git("add", ".gitignore", ".env.example", "app.txt")
            (root / "app.txt").write_bytes(b"ghp_" + b"B" * 36)
            issues, scanned, _ = repository_issues(root)
            self.assertEqual(issues, [])
            self.assertEqual(scanned, 3)
            git("add", "app.txt")
            issues, _, _ = repository_issues(root)
            self.assertEqual(len(issues), 1)
            self.assertIn("Potential GitHub token", issues[0])
            self.assertNotIn("B" * 36, issues[0])


class ContainerSecurityTests(unittest.TestCase):
    def test_known_good_application_containers(self):
        for service in ("backend", "ml-service", "frontend"):
            self.assertEqual(container_issues(service, healthy_container(service), "10001"), [])

    def test_public_port_binding_is_rejected(self):
        info = healthy_container("backend")
        info["ports"]["8080/tcp"][0]["HostIp"] = "0.0.0.0"
        self.assertTrue(any("non-loopback" in issue for issue in container_issues("backend", info, "10001")))

    def test_ipv6_loopback_is_allowed(self):
        info = healthy_container("backend")
        info["ports"]["8080/tcp"][0]["HostIp"] = "::1"
        self.assertEqual(container_issues("backend", info, "10001"), [])

    def test_root_privileged_and_missing_hardening_are_rejected(self):
        info = healthy_container("frontend")
        info.update({"privileged": True, "securityOpts": [], "capDrop": [], "networkMode": "host"})
        issues = container_issues("frontend", info, "0")
        self.assertEqual(len(issues), 5)

    def test_added_capability_is_rejected(self):
        info = healthy_container("backend")
        info["capAdd"] = ["NET_ADMIN"]
        self.assertTrue(any("additional Linux capabilities" in issue for issue in container_issues("backend", info, "10001")))

    def test_ml_writable_model_is_rejected(self):
        info = healthy_container("ml-service")
        info["mounts"][0]["RW"] = True
        self.assertTrue(any("read-only" in issue for issue in container_issues("ml-service", info, "10001")))

    def test_host_runtime_socket_is_rejected(self):
        info = healthy_container("backend")
        info["mounts"].append({"Source": "/var/run/docker.sock", "Destination": "/run/docker.sock"})
        self.assertTrue(any("socket" in issue for issue in container_issues("backend", info, "10001")))

    def test_expected_network_topology(self):
        info = {service: healthy_container(service) for service in EXPECTED_PORTS}
        info["backend"]["networks"]["monitoring"] = {}
        info["prometheus"]["networks"] = {"monitoring": {}}
        info["grafana"]["networks"] = {"monitoring": {}}
        self.assertEqual(network_issues(info), [])
        bad = copy.deepcopy(info)
        bad["postgres"]["networks"]["monitoring"] = {}
        self.assertTrue(any("postgres" in issue for issue in network_issues(bad)))


if __name__ == "__main__":
    unittest.main()
