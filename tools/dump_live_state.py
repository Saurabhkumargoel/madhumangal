import json, time, subprocess
from pathlib import Path

bridge = Path(r"I:\My Drive\Madhumangal_Agent_Bridge")
ops = sorted([p.name for p in (bridge / "master_ops").glob("*.op.json")]) if (bridge / "master_ops").exists() else []
reports = [p.name for p in sorted((bridge / "inbox").glob("*.md"), key=lambda p: p.stat().st_mtime, reverse=True)[:5]] if (bridge / "inbox").exists() else []
procs = subprocess.check_output(["powershell", "-NoProfile", "-Command", "Get-CimInstance Win32_Process -Filter \"Name='python.exe'\" | Select-Object -ExpandProperty CommandLine"], text=True, errors="ignore").splitlines()
state = {"ts": time.strftime("%Y-%m-%d %H:%M:%S"), "queued_ops": ops, "recent_reports": reports, "python_procs": [p.strip() for p in procs if p.strip()]}
out = Path(r"C:\Users\saura\Documents\Projects\transcribe\.shared\live_manager_state.json")
out.parent.mkdir(parents=True, exist_ok=True)
out.write_text(json.dumps(state, indent=2), encoding="utf-8")
print(out.read_text(encoding="utf-8"))
