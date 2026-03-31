# AGENTS.md - bb-vtt

> "Simple is the opposite of complex. Easy is the opposite of hard."
> — Rich Hickey

## Philosophy

We write **situated programs** that are reliable, robust, and data-driven. This is a small, focused babashka CLI tool for WebVTT transcript workflows.

______________________________________________________________________

## Code Principles

### Simple Over Easy (Hickey)

- **Complexity is the enemy** - Don't twist things together
- Compose simple functions that do one thing well
- Choose simple constructs even when they're unfamiliar

### Actions, Calculations, Data (Normand)

Keep these distinct:

- **Actions** - Functions with side effects (I/O, file ops)
- **Calculations** - Pure functions, deterministic, testable
- **Data** - Maps, vectors, primitives

### Functional Core, Imperative Shell

- Core business logic: pure functions (calculations)
- Shell: handles side effects, orchestration, I/O
- Push impurity to the edges
- Test the core thoroughly, shell sparingly

### Data-Driven

- Maps over objects
- Functions over methods
- Transformations over mutations

______________________________________________________________________

## Development Workflow

### Research First

Before implementing features:

1. Read the existing codebase to understand patterns
2. Search for existing solutions in the ecosystem
3. Check if similar functionality exists elsewhere

### Test-Driven

- **Write tests first** for pure functions
- **Integration tests** for CLI behavior
- Test the round-trip: parse → transform → serialize

### YAGNI

- Don't build for imagined futures
- Solve today's problem
- Abstractions are a cost, not a benefit

______________________________________________________________________

## Technical Standards

### Formatting & Linting

Always format and lint before committing:

```bash
# Format
nix run nixpkgs#cljfmt -- --fix src/ test/

# Lint
nix run nixpkgs#clj-kondo -- --lint src/ --lint test/
```

### Running Tests

```bash
bb test/core_test.clj
```

### Running Commands

```bash
# Convert JSON to VTT
bb convert -i transcript.json -o transcript.vtt

# Shift timestamps
bb shift -i transcript.vtt --by 30 -o shifted.vtt

# Pipe together
bb convert -i transcript.json | bb shift --by 30
```

### Adding Dependencies

This is a babashka script. Keep deps minimal. If you need a new library:

1. Check if babashka already includes it (see `bb --help`)
2. Add to `bb.edn` under `:deps`
3. Test that the script still works

______________________________________________________________________

## Code Organization

```
src/
  core.clj           # CLI entry, I/O orchestration
  vtt/
    core.clj        # format-timestamp, cues->vtt (pure)
    parser.clj      # parse-vtt, parse-timestamp (pure)
  whisper/
    core.clj        # JSON parsing, format detection (pure)
  transcript/
    shift.clj       # shift-cues (pure)

test/
  core_test.clj     # Tests for all pure functions
```

### Naming Conventions

- Namespaces: `vtt.core`, `whisper.core`, `transcript.shift`
- Pure functions: `format-timestamp`, `parse-vtt`, `shift-cues`
- I/O functions: `read-input!`, `write-output!` (bang suffix)

### Public API

Document public functions with docstrings:

```clojure
(defn format-timestamp
  "Converts float seconds to a WebVTT timestamp string.
   e.g. 3661.5 → \"01:01:01.500\""
  [seconds]
  ...)
```

______________________________________________________________________

## Git Workflow

### Branches

- `main` - Ready-to-use code
- Feature branches for new work: `feat/speaker-tags`, `fix/timestamp-rounding`

### Commits

- Keep commits focused and atomic
- Use conventional commits if helpful: `feat:`, `fix:`, `refactor:`

### Before Committing

1. Run `bb test/core_test.clj`
2. Run `nix run nixpkgs#cljfmt -- --fix src/ test/`
3. Run `nix run nixpkgs#clj-kondo -- --lint src/ --lint test/`
4. Review changes with `git diff`

______________________________________________________________________

## Input Formats

### Whisper / Groq JSON
```json
{
  "task": "transcribe",
  "language": "en",
  "duration": 1403.8,
  "segments": [
    { "id": 0, "start": 0.0, "end": 3.36, "text": " Hello." }
  ]
}
```

### Auphonic JSON (with speaker diarization)
```json
[
  {
    "start": 11.375,
    "end": 16.235,
    "text": "Hello, friends...",
    "speaker": "Chris",
    "track": 0,
    "confidence": 1.0
  }
]
```

### WebVTT
```
WEBVTT

00:00:11.375 --> 00:00:16.235
<v Chris>Hello, friends, and welcome back...
```
