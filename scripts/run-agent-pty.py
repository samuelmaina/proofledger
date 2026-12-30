#!/usr/bin/env python3
"""Run one Freebuff CLI role session in a pseudo-terminal.

Usage: run-agent-pty.py <name> <cwd> <prompt> [timeout-seconds]

The role prompt must tell the agent to write .agent-done in its worktree when
finished. This script waits for that file, then ends the session and saves a
plain-text log under .agent-runs/ in the repository root.
"""
from __future__ import annotations

import os
import pty
import re
import select
import signal
import sys
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent


def plain_text(raw: bytes) -> str:
    text = re.sub(rb"\x1b\[[0-9;?]*[ -/]*[@-~]", b"", raw).decode("utf-8", "ignore")
    text = re.sub(r"\x1b\][^\x07\x1b]*(?:\x07|\x1b\\)", "", text)
    text = re.sub(r"[\x00-\x08\x0b-\x1f\x7f]", "", text)
    return text


def drain(fd: int, seconds: float, buf: bytearray, sink=None) -> None:
    end = time.time() + seconds
    while time.time() < end:
        ready, _, _ = select.select([fd], [], [], 0.25)
        if not ready:
            continue
        try:
            chunk = os.read(fd, 65536)
        except OSError:
            return
        if not chunk:
            return
        buf.extend(chunk)
        if sink is not None:
            sink.write(chunk)
            sink.flush()


def main() -> int:
    if len(sys.argv) < 4:
        print(__doc__)
        return 2
    name, cwd, prompt = sys.argv[1], Path(sys.argv[2]).resolve(), sys.argv[3]
    timeout = int(sys.argv[4]) if len(sys.argv) > 4 else 1200
    done = cwd / ".agent-done"
    if done.exists():
        done.unlink()
    log_dir = ROOT / ".agent-runs"
    log_dir.mkdir(exist_ok=True)
    raw_path = log_dir / f"{name}.raw.log"

    pid, fd = pty.fork()
    if pid == 0:
        os.chdir(cwd)
        os.execvp("freebuff", ["freebuff", "--trust-agents"])

    buf = bytearray()
    exit_code = 0
    model_choice_steps = 0
    tail = ""
    raw_sink = raw_path.open("wb")
    try:
        drain(fd, 4.0, buf, raw_sink)
        raw_sink.write(b"\n[[PROMPT]] " + prompt.encode("utf-8") + b"\n")
        raw_sink.flush()
        os.write(fd, b"\x1b[200~" + prompt.encode("utf-8") + b"\x1b[201~\r")
        started = time.time()
        while time.time() - started < timeout:
            drain(fd, 0.5, buf, raw_sink)
            tail = (tail + plain_text(bytes(buf)))[-12000:]
            buf.clear()
            # The default model can cost more hours than the account has left.
            # Choose the highlighted cheapest model, then continue the prompt.
            if model_choice_steps == 0 and ("Not enough hours" in tail or "Choose another model" in tail):
                os.write(fd, b"\r")
                model_choice_steps = 1
            elif model_choice_steps == 1 and ("STANDARD" in tail or "Recommended" in tail or "Cheapest" in tail):
                os.write(fd, b"\r")
                model_choice_steps = 2
            if done.exists() and done.stat().st_size > 0:
                break
        else:
            exit_code = 124
        print(f"[agent-runner] {name}: done={done.exists()} elapsed={int(time.time()-started)}s", flush=True)
        try:
            os.write(fd, b"/exit\r")
        except OSError:
            pass
        drain(fd, 1.0, buf, raw_sink)
    finally:
        try:
            os.kill(pid, signal.SIGTERM)
        except ProcessLookupError:
            pass
        try:
            os.waitpid(pid, 0)
        except ChildProcessError:
            pass
        raw_sink.close()
        raw = raw_path.read_bytes()
        text_path = log_dir / f"{name}.log"
        text_path.write_text(plain_text(raw), encoding="utf-8")
        print(f"[agent-runner] {name}: log={text_path.relative_to(ROOT)} exit={exit_code}", flush=True)
    return exit_code


if __name__ == "__main__":
    raise SystemExit(main())
