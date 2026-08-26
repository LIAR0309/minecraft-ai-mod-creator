# Development

Use Java 25, Python 3.11+, and the checked-in Gradle 9.5.1 wrapper.

```powershell
cd ai-server
python -m venv .venv
.venv\Scripts\python -m pip install -e ".[dev,bundle]"
cd ..
scripts\verify.ps1
```

`verify.ps1` runs pytest, Ruff, strict mypy, schema export/diff input generation, and the complete
Fabric build/tests. CI performs the same API-key-free gates. The paid real-provider smoke test is
skipped unless `AIMOD_RUN_OPENAI_SMOKE=1` and `OPENAI_API_KEY` are both present.

For a local game run, start the source sidecar with `python -m ai_mod_creator.main` or the injected
acceptance server documented in the README, then run `minecraft-mod/gradlew.bat runClient`. The
Fabric configuration is written to `run/config/aimodcreator/config.json`; secrets never belong in
that file. Build a redistributable Windows sidecar with `scripts/build-sidecar.ps1`.
