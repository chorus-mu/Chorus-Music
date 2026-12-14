# ChorusDeck Testing & Verification Guide (`docs/TESTING.md`)

## 1. Overview & Quality Philosophy

ChorusDeck maintains a comprehensive testing pipeline across frontend type checking, Svelte component audits, Rust unit tests, and end-to-end integration tests.

---

## 2. Frontend Verification

### 2.1 Svelte & TypeScript Check
Verifies all Svelte components, TypeScript interfaces, and store contracts:
```bash
cd ui
pnpm check
```
**Expected Output:** `svelte-check found 0 errors and 0 warnings`

### 2.2 Frontend Production Build
Validates Vite bundling, asset resolution, and CSS compilation:
```bash
cd ui
pnpm build
```

---

## 3. Backend Rust Verification

### 3.1 Cargo Check (Workspace)
Verifies all crates compile without type or borrow checker errors:
```bash
cargo check --workspace
```

### 3.2 Unit & Integration Tests
Runs the complete test suite across all workspace crates:
```bash
# Run all workspace unit tests
cargo test --workspace

# Run database tests specifically (including roundtrip export/import)
cargo test -p chorusdeck-app -- db::tests
```

### 3.3 Core Test Modules
- `db::tests::library_export_and_import_roundtrip`: Verifies atomic local-first backup export and import.
- `lyrics::tests`: Tests LRC, TTML, and synced lyrics parsers without requiring external server credentials.
- `local::tests`: Validates tag extraction and local filesystem path resolution.
- `player::tests`: Audio device and stream buffer state machines.
