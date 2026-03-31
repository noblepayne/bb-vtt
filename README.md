# bb-vtt

A small babashka CLI for working with WebVTT transcripts.

## Install

```bash
# With Nix
nix run github:anomalyco/bb-vtt

# Or just use bb directly
bb convert -i transcript.json
```

## Usage

```bash
# Convert JSON → VTT
bb convert -i transcript.json -o transcript.vtt
cat transcript.json | bb convert > out.vtt

# Shift timestamps (e.g., add 30s for ad pre-roll)
bb shift -i transcript.vtt --by 30 -o shifted.vtt
bb convert -i transcript.json | bb shift --by 30

# Get help
bb convert --help
bb shift --help
```

## Input Formats

### Whisper / Groq
```json
{"task":"transcribe","segments":[{"start":0,"end":3.36,"text":"Hello."}]}
```

### Auphonic (with speaker diarization)
```json
[{"start":11.375,"end":16.235,"text":"Hello.","speaker":"Brent"}]
```

## Output

WebVTT with optional speaker tags:
```
WEBVTT

00:00:00.000 --> 00:00:03.360
<v Brent>Hello, friends...
```

## Development

```bash
nix develop

# Test
bb test/core_test.clj

# Lint & format
nix run nixpkgs#clj-kondo -- --lint src/ test/
nix run nixpkgs#cljfmt -- fix src/ test/
```

## Credits

Inspired by [vidstack/captions](https://github.com/vidstack/captions)
