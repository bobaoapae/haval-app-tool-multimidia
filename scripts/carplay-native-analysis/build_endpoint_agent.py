#!/usr/bin/env python3
"""Bundle the complete Frida Java endpoint offline; never contact the head unit."""
import argparse
import json
import os
from pathlib import Path
import shutil
import subprocess
import tempfile

from cold_passthrough_controller import (
    REMOTE_BRIDGE, ENDPOINT_STATUS_MANUAL, ENDPOINT_STATUS_PROCESS,
    endpoint_agent_entry, read_endpoint_bundle, sha256_bytes, validate_endpoint_module,
)

ROOT = Path(__file__).resolve().parent
AGENT = ROOT / "agent"


def _compiler_command() -> list:
    """The pinned frida-compile. Windows can't exec npm's .bin shim, so run its CLI with node."""
    if os.name != "nt":
        return [str(AGENT / "node_modules/.bin/frida-compile")]
    package = json.loads((AGENT / "node_modules/frida-compile/package.json").read_text(encoding="utf-8"))
    cli = package["bin"] if isinstance(package["bin"], str) else package["bin"]["frida-compile"]
    return [shutil.which("node") or "node", str(AGENT / "node_modules/frida-compile" / cli)]


def _link_node_modules(link: Path) -> None:
    """Symlink, or on Windows without the symlink privilege, a junction (needs none)."""
    try:
        link.symlink_to(AGENT / "node_modules", target_is_directory=True)
    except OSError:
        if os.name != "nt":
            raise
        import _winapi
        _winapi.CreateJunction(str(AGENT / "node_modules"), str(link))


def build(output: Path, *, bridge_path: str = REMOTE_BRIDGE,
          status_mode: str = ENDPOINT_STATUS_MANUAL) -> dict:
    manifest_path = output.with_suffix(output.suffix + ".manifest.json")
    if output.exists() or manifest_path.exists():
        raise ValueError("Use a new output path; existing bundles are never overwritten")
    package = json.loads((AGENT / "package.json").read_text())
    if package.get("type") != "module":
        raise ValueError("Frida agent package must declare type=module")
    versions = {}
    for name in ("frida-java-bridge", "frida-compile"):
        actual = json.loads((AGENT / "node_modules" / name / "package.json").read_text())["version"]
        expected = (package.get("dependencies", {}) | package.get("devDependencies", {}))[name]
        if actual != expected:
            raise ValueError("Installed dependency differs from pinned version: " + name)
        versions[name] = actual
    compiler = _compiler_command()
    source = (ROOT / "carplay_clean_map_endpoint.js").read_text(encoding="utf-8")
    entry = endpoint_agent_entry(source, bridge_path=bridge_path, status_mode=status_mode)
    output.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix=".bundle-", dir=AGENT) as temporary:
        _link_node_modules(Path(temporary) / "node_modules")
        (Path(temporary) / "package.json").write_text('{"type":"module"}\n')
        entry_path = Path(temporary) / "agent.js"
        entry_path.write_text(entry, encoding="utf-8", newline="\n")
        subprocess.run([*compiler, str(entry_path), "-S", "-o", str(output)], check=True, cwd=temporary)
    payload = output.read_bytes()
    validate_endpoint_module(payload)
    manifest = {
        "kind": "impulse-clean-map-frida-agent-v1",
        "bundleSha256": sha256_bytes(payload),
        "bundleBytes": len(payload),
        "entrySha256": sha256_bytes(entry.encode()),
        "packageLockSha256": sha256_bytes((AGENT / "package-lock.json").read_bytes()),
        "packageJsonSha256": sha256_bytes((AGENT / "package.json").read_bytes()),
        "moduleMode": "esm-node16",
        "javaBridgeVersion": versions["frida-java-bridge"],
        "compilerVersion": versions["frida-compile"],
        "bridgePath": bridge_path,
        "statusMode": status_mode,
        "androidRuntimeValidated": False,
    }
    manifest_path.write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8", newline="\n")
    read_endpoint_bundle(output, bridge_path=bridge_path, status_mode=status_mode)
    return manifest


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, default=AGENT / "dist/clean-map-agent.js")
    parser.add_argument("--bridge-path", default=REMOTE_BRIDGE)
    parser.add_argument("--status-mode", choices=[ENDPOINT_STATUS_MANUAL, ENDPOINT_STATUS_PROCESS],
                        default=ENDPOINT_STATUS_MANUAL)
    args = parser.parse_args()
    print(json.dumps(build(args.output.resolve(), bridge_path=args.bridge_path,
                           status_mode=args.status_mode), indent=2))


if __name__ == "__main__":
    main()
