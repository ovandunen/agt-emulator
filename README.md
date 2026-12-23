# AGT e-invoicing emulator

Unofficial stateful stand-in for the seven SIGT electronic-invoicing services. It is not a certified AGT system. Every response carries `X-Emulator: true`.

The gazette PDF is the legal text. `agt-decree-683-25.openapi.yaml` is an unofficial transcription. Where they differ, the PDF wins. See `ASSUMPTIONS.md` and `TRACEABILITY.md`.

## Run

Java 21:

```bash
./mvnw quarkus:dev
```

Tests:

```bash
./mvnw verify
```

Docker:

```bash
docker compose up --build
./smoke.sh
```

Keys, when signature checks are on:

```bash
./scripts/generate-keys.sh
```

Default calls use HTTP Basic `emulator` / `emulator`. Set `agt.emulator.auth.enabled=false` to switch authentication off. Admin routes under `/_emulator` answer only when `agt.emulator.admin=true`.

Services are POST JSON under `/sigt/fe/v1`. `solicitarSerie` and `listarSeries` are also available under `/sigt/fe/ws/v1`.
