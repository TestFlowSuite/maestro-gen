# Maestro-Gen

Auto-generate [Maestro](https://maestro.mobile.dev/) E2E tests for Android apps from git diffs using LLMs.

Maestro-Gen analyzes your code changes, uses an LLM to plan meaningful test scenarios, generates valid Maestro YAML test files, and delivers them via local write, git commit, or pull request. It runs as both a CLI tool and a GitHub Action.

## Quick Start

### CLI

```bash
# Build the fat JAR
./gradlew :cli:shadowJar

# Generate tests from the last commit
java -jar cli/build/libs/maestro-gen.jar generate \
  --provider anthropic \
  --api-key $ANTHROPIC_API_KEY \
  --base HEAD~1

# Plan only (no generation)
java -jar cli/build/libs/maestro-gen.jar plan \
  --provider anthropic \
  --api-key $ANTHROPIC_API_KEY \
  --base HEAD~3

# Validate existing tests
java -jar cli/build/libs/maestro-gen.jar validate .maestro/

# Show resolved config
java -jar cli/build/libs/maestro-gen.jar config
```

### GitHub Action

```yaml
name: Generate E2E Tests
on:
  pull_request:
    types: [opened, synchronize]

jobs:
  maestro-gen:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
        with:
          fetch-depth: 0

      - uses: example/maestro-gen@v1
        with:
          provider: anthropic
          api_key: ${{ secrets.ANTHROPIC_API_KEY }}
          delivery: commit
          max_tests: 5
```

## Configuration

Configuration is resolved with the following precedence (highest wins):

1. CLI arguments (`--provider`, `--model`, etc.)
2. Environment variables (`MAESTRO_GEN_API_KEY`, etc.)
3. Config file (`.maestro-gen.yml` in project root)
4. Built-in defaults

### Config File

Create `.maestro-gen.yml` in your project root:

```yaml
provider: anthropic
model: claude-sonnet-4-20250514

output_dir: .maestro/tests/generated
delivery: local
max_tests_per_run: 10
max_parallel: 3
token_budget: 100000

app_id: com.example.myapp
launcher_activity: com.example.myapp.MainActivity

accessibility_checks: true
screenshots: true
api_mocks: false
fixture_threshold: 2
```

### Environment Variables

| Variable | Description |
|---|---|
| `MAESTRO_GEN_API_KEY` | LLM API key |
| `MAESTRO_GEN_PROVIDER` | LLM provider (`anthropic`, `openai`, `custom`) |
| `MAESTRO_GEN_MODEL` | Model name |
| `MAESTRO_GEN_BASE_URL` | Custom LLM endpoint URL |
| `MAESTRO_GEN_BASE_REF` | Base git ref for diff |
| `MAESTRO_GEN_HEAD_REF` | Head git ref for diff |
| `MAESTRO_GEN_OUTPUT_DIR` | Output directory |
| `MAESTRO_GEN_DELIVERY` | Delivery mode |
| `MAESTRO_GEN_MAX_TESTS` | Max tests per run |
| `MAESTRO_GEN_TOKEN_BUDGET` | Token budget |
| `MAESTRO_GEN_APP_ID` | Android app package name |
| `MAESTRO_GEN_LAUNCHER_ACTIVITY` | Launcher activity class |

### CLI Options

```
maestro-gen generate [options]

  --provider       LLM provider: anthropic, openai, custom
  --model          LLM model name (defaults per provider)
  --api-key        LLM API key (or set MAESTRO_GEN_API_KEY)
  --base-url       Custom LLM base URL (required for custom provider)
  --base           Base git ref for diff (default: HEAD~1)
  --head           Head git ref for diff (default: HEAD)
  --repo           Path to git repository (default: .)
  -o, --output     Output directory (default: .maestro/tests/generated)
  --delivery       Delivery mode: local, commit, pr (default: local)
  --max-tests      Maximum tests to generate (default: 10)
  --app-id         Android app package name (auto-detected if not set)
  --launcher       Launcher activity class (auto-detected if not set)
  -v, --verbose    Verbose output
  --dry-run        Don't write files or create commits
  --use-cli-git    Use CLI git/gh instead of JGit
```

## Pipeline

Maestro-Gen runs an 8-stage pipeline:

| # | Stage | What It Does | Uses LLM |
|---|---|---|---|
| 1 | **Diff Analysis** | Parse unified diff, filter out build artifacts, lockfiles, and images | No |
| 2 | **File Classification** | Categorize each file (Activity, Fragment, Composable, ViewModel, etc.) and score UI impact 0–1 | No |
| 3 | **Project Detection** | Parse `build.gradle.kts` and `AndroidManifest.xml` for package name, SDK versions, Compose usage, dependencies | No |
| 4 | **Test Planning** | Send classified diff + project context to LLM, receive a prioritized JSON test plan | Yes |
| 5 | **Test Generation** | For each plan item, LLM generates Maestro YAML (with style examples from existing tests) | Yes |
| 6 | **Post-Processing** | Validate YAML syntax, normalize appId/selectors, inject accessibility and screenshot steps | No |
| 7 | **Fixture Extraction** | Extract repeated command sequences into shared YAML flow files | No |
| 8 | **Delivery** | Write files locally, commit to branch, or create a pull request | No |

Stages 1–4 are mandatory (failure halts the pipeline). Stage 5 is partially recoverable (individual test failures are skipped). Stages 6–7 warn and continue on failure.

## LLM Providers

### Anthropic (default)

```bash
java -jar maestro-gen.jar generate --provider anthropic --api-key $KEY
```

Default model: `claude-sonnet-4-20250514`

### OpenAI

```bash
java -jar maestro-gen.jar generate --provider openai --api-key $KEY --model gpt-4o
```

Default model: `gpt-4o`

### Custom (OpenAI-compatible)

```bash
java -jar maestro-gen.jar generate \
  --provider custom \
  --api-key $KEY \
  --base-url https://my-llm-proxy.example.com \
  --model my-model
```

Uses the OpenAI Chat Completions API format with a configurable base URL.

## Delivery Modes

### Local (default)

Writes generated test files to the output directory without any git operations.

### Commit

Writes files and creates a git commit on the current branch.

```bash
java -jar maestro-gen.jar generate --delivery commit
```

### Pull Request

Creates a new branch, commits files, pushes, and opens a PR via `gh`. Requires the GitHub CLI to be installed and authenticated.

```bash
java -jar maestro-gen.jar generate --delivery pr --use-cli-git
```

## Features

### File Classification

Files are automatically categorized and scored for UI impact:

| Category | UI Impact Score |
|---|---|
| Activity, Composable | 0.9 |
| Fragment | 0.85 |
| Layout XML | 0.8 |
| Navigation | 0.7 |
| Adapter | 0.6 |
| ViewModel | 0.5 |
| Manifest | 0.4 |
| Network, Resource | 0.3 |
| Repository, Service | 0.2 |
| Data Model | 0.15 |
| Database, Build Config | 0.1 |
| Test | 0.0 |

Scores are slightly boosted for larger diffs. The planning stage prioritizes files with higher UI impact.

### Accessibility Checks

When enabled (default), `waitForAnimationToEnd` steps are injected after navigation actions like `tapOn` and `openLink`.

### Screenshot Capture

When enabled (default), `takeScreenshot` steps are injected after `assertVisible` commands to capture key visual states. Screenshots are named `{test_name}_state_{n}`.

### Fixture Extraction

When the same command sequence appears in multiple tests (configurable threshold, default 2), it is extracted into a shared YAML flow file under `shared/` and replaced with `runFlow` references.

### Style Matching

If existing Maestro tests are found in `.maestro/`, up to 3 are included as style examples in the generation prompt so the LLM matches your team's conventions.

### Token Budget Management

Token usage is tracked across all LLM calls. A cost estimate is reported at the end based on the model used. Set `token_budget` to limit total token consumption.

### Parallel Generation

Tests are generated concurrently using Kotlin coroutines with a configurable semaphore (default 3 parallel calls).

## Project Detection

Maestro-Gen automatically detects project metadata by parsing:

- **`build.gradle.kts` / `build.gradle`** — `applicationId`, `minSdk`, `targetSdk`, `compileSdk`, and dependency detection (Compose, Navigation, Hilt, Retrofit, Room)
- **`AndroidManifest.xml`** — `package` name and launcher activity (via `MAIN` + `LAUNCHER` intent filter)

Override auto-detected values with `--app-id` and `--launcher`.

## Error Handling

- **Custom exceptions** — `MaestroGenException` sealed class with specific subtypes: `ConfigurationError`, `GitError`, `DiffParseError`, `LlmError`, `LlmRateLimitError`, `LlmResponseParseError`, `PipelineError`, `YamlValidationError`, `DeliveryError`, `ProjectDetectionError`, `TokenBudgetExceeded`
- **LLM retries** — Exponential backoff for 429 (rate limit) and 5xx errors, up to 3 retries. Honors `Retry-After` headers.
- **Parse failure retry** — If the LLM returns unparseable JSON/YAML, one retry is attempted.
- **Partial recovery** — Individual test generation failures are skipped; remaining tests still proceed.

## Project Structure

```
maestro-gen/
├── build.gradle.kts              # Root build config
├── settings.gradle.kts
├── gradle/libs.versions.toml     # Version catalog
├── core/                         # Shared library
│   └── src/main/kotlin/com/maestrogen/core/
│       ├── config/               # MaestroGenConfig, ConfigLoader
│       ├── pipeline/             # Pipeline, PipelineStage, PipelineContext, PipelineBuilder
│       ├── diff/                 # DiffParser, DiffAnalysisStage
│       ├── classification/       # FileClassifier, FileClassificationStage
│       ├── project/              # ProjectMetadata, ProjectDetectionStage
│       ├── planning/             # TestPlan, TestPlanningStage
│       ├── generation/           # TestGenerationStage
│       ├── postprocess/          # PostProcessingStage
│       ├── fixtures/             # FixtureExtractionStage
│       ├── delivery/             # DeliveryStrategy, Local/Commit/PR implementations
│       ├── llm/                  # LlmProvider, Anthropic/OpenAI providers
│       ├── git/                  # GitOperations, JGit/CLI implementations
│       └── util/                 # Exceptions, TokenTracker, FileHelpers
├── cli/                          # CLI entry point (Clikt)
│   └── src/main/kotlin/com/maestrogen/cli/
│       ├── Main.kt               # Subcommand router
│       ├── GenerateCommand.kt    # Full pipeline
│       ├── PlanCommand.kt        # Plan only
│       ├── ValidateCommand.kt    # YAML validation
│       └── ConfigCommand.kt      # Show config
├── github-action/
│   ├── action.yml                # GitHub Action metadata
│   ├── Dockerfile                # Multi-stage build
│   └── entrypoint.sh             # INPUT_* → CLI flags
└── docs/
```

## Tech Stack

| Component | Library |
|---|---|
| Language | Kotlin 2.0 |
| Async | kotlinx.coroutines |
| CLI | Clikt 5.0 |
| HTTP | Ktor Client 3.0 (CIO engine) |
| JSON | kotlinx-serialization |
| YAML | kaml |
| Git | JGit 7.0 + CLI fallback |
| Logging | SLF4J + Logback |
| Packaging | Shadow plugin (fat JAR) |

## Building

```bash
# Compile
./gradlew compileKotlin

# Build fat JAR
./gradlew :cli:shadowJar

# Run tests
./gradlew test

# Output JAR location
ls cli/build/libs/maestro-gen.jar
```

## License

MIT
