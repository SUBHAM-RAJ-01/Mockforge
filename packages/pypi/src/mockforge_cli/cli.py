import argparse
import os
import shutil
import subprocess
import sys
import threading
import time
import urllib.request
import webbrowser
from pathlib import Path

from . import __version__

DEFAULT_JAR_URL = os.environ.get(
    "MOCKFORGE_JAR_URL",
    f"https://github.com/SUBHAM-RAJ-01/Mockforge/releases/download/v{__version__}/mockforge-backend-{__version__}.jar",
)
DEFAULT_DOCKER_IMAGE = os.environ.get(
    "MOCKFORGE_DOCKER_IMAGE",
    f"ghcr.io/subham-raj-01/mockforge:{__version__}",
)


def wait_and_open(port: str, should_open: bool) -> None:
    if not should_open:
        return
    url = f"http://localhost:{port}"
    health_url = f"{url}/_mockforge/health"
    deadline = time.time() + 45
    while time.time() < deadline:
        try:
            with urllib.request.urlopen(health_url, timeout=1.5) as resp:
                if resp.status == 200:
                    print(f"MockForge is ready! Opening {url}")
                    webbrowser.open(url)
                    return
        except Exception:
            time.sleep(0.8)


def download_jar(url: str, dest: Path) -> None:
    dest.parent.mkdir(parents=True, exist_ok=True)
    print(f"Downloading MockForge v{__version__} runtime JAR...")
    req = urllib.request.Request(url, headers={"User-Agent": f"mockforge-cli/{__version__}"})
    with urllib.request.urlopen(req) as resp, open(dest, "wb") as out:
        shutil.copyfileobj(resp, out)
    print(f"Saved to {dest}")


def main(argv=None) -> int:
    parser = argparse.ArgumentParser(
        prog="mockforge",
        description="MockForge CLI — Local-first API Mocking & Backend Simulation Platform",
    )
    parser.add_argument("-v", "--version", action="version", version=f"mockforge-cli v{__version__}")

    subparsers = parser.add_subparsers(dest="command")
    start_p = subparsers.add_parser("start", help="Start the MockForge server")
    start_p.add_argument("-p", "--port", default=os.environ.get("MOCKFORGE_PORT", "8080"), help="Port (default: 8080)")
    start_p.add_argument(
        "-d",
        "--home",
        default=os.environ.get("MOCKFORGE_HOME", str(Path.home() / ".mockforge" / "data")),
        help="SQLite data directory",
    )
    start_p.add_argument("--jar", default=os.environ.get("MOCKFORGE_JAR", ""), help="Path to local runtime JAR")
    start_p.add_argument("--docker", action="store_true", help="Run via Docker instead of local Java 21")
    start_p.add_argument("--no-open", action="store_true", help="Do not open browser automatically")

    args = parser.parse_args(argv)
    if args.command is None:
        args = parser.parse_args(["start"])

    port = str(args.port)
    url = f"http://localhost:{port}"

    if args.docker:
        print(f"Starting MockForge via Docker on {url}...")
        threading.Thread(target=wait_and_open, args=(port, not args.no_open), daemon=True).start()
        return subprocess.call(
            [
                "docker",
                "run",
                "--rm",
                "-p",
                f"{port}:8080",
                "-v",
                "mockforge-data:/var/lib/mockforge",
                DEFAULT_DOCKER_IMAGE,
            ]
        )

    if shutil.which("java") is None:
        print("Error: Java 21+ is required (or pass --docker to run in Docker).", file=sys.stderr)
        return 1

    cached_jar = Path.home() / ".mockforge" / f"mockforge-backend-{__version__}.jar"
    jar_path = Path(args.jar) if args.jar else cached_jar

    if not jar_path.exists():
        download_jar(DEFAULT_JAR_URL, jar_path)

    home_dir = Path(args.home)
    home_dir.mkdir(parents=True, exist_ok=True)
    print(f"Starting MockForge v{__version__} at {url} (data: {home_dir})")

    env = os.environ.copy()
    env["MOCKFORGE_PORT"] = port
    env["MOCKFORGE_HOME"] = str(home_dir)

    threading.Thread(target=wait_and_open, args=(port, not args.no_open), daemon=True).start()
    try:
        return subprocess.call(["java", "-jar", str(jar_path)], env=env)
    except KeyboardInterrupt:
        return 0


if __name__ == "__main__":
    sys.exit(main())
