# Architecture

CodeTabs has no third-party runtime dependencies. It uses Java, Swing and the IntelliJ Platform editor and PSI APIs. The Java 6 language and bytecode target allows the source to be built against a historical platform.

## Modules

| Component | Responsibility |
| --- | --- |
| `core.Symbol` | Immutable declaration coordinates, category and signature. |
| `core.MarkerLayout` | Proportional line mapping, collision grouping and active-symbol selection. |
| `core.Options` | Display preferences and value comparisons. |
| `ide.CodeTabsComponent` | Legacy-compatible application lifecycle and editor attachment/disposal. |
| `ide.SymbolScanner` | Shared PSI traversal, source ordering and deduplication; legacy PHP and TypeScript discovery. |
| `ide.PsiSyntaxNode` | Read-only adapter for optional language PSI, with cached reflection. |
| `core.JavaScriptProvider`, `core.StylesheetProvider`, `core.HtmlProvider` | Language-specific declaration selection and bounded source previews. |
| `core.SyntaxNode`, `core.SemanticSource` | Structural input and validated host coordinates for semantic providers. |
| `ide.CodeTabsPanel` | Marker painting, interaction, folding, navigation, cached overview and listeners. |
| `ide.ViewToolbar` | Adaptive Swing controls for independent view toggles and quick options. |
| `ide.MinimapRenderer` | Bounded rendering using the editor's syntax highlighter. |
| `ide.Settings` | IDE-managed persistent preferences. |
| `ide.CodeTabsConfigurable` | Native settings page. |

## Editor integration

The component subscribes to editor creation and release events, then adds a Swing component to the right-hand slot of a compatible editor container. The native editor, gutter and scrollbar are not removed or replaced. If the container is incompatible or the slot is occupied, the panel is not attached. Modern editor-kind information is consulted when available to exclude auxiliary editors. Split editors own separate panels.

The application component registration is intentional for the historical platform baseline. A restart may be necessary when installing or uninstalling the plugin. Editor layout integration is a compatibility-sensitive boundary, even though it uses public editor accessors and standard Swing layout classes.

## Declaration discovery

The scanner reads the IDE's language PSI under a read action on a pooled thread. It identifies known language declaration interfaces by qualified type name, avoiding direct linkage against particular PHP, JavaScript, stylesheet or HTML plugin binaries. Results consist of immutable offsets, line numbers, categories and short signatures; no PSI objects are retained in the view. Results are sorted and deduplicated across mixed-language PSI roots.

The scanner shares a single node and symbol budget across language roots. New providers consume syntax nodes and validated host-document ranges rather than parsing the source as free text. The stylesheet provider shares rule selection across CSS, Sass and SCSS. Symbols distinguish their navigation anchor from their containment range and carry a Detailed-only flag. Density and private/type filters act on the immutable results without rescanning valid PSI; stylesheet categories are independent of the existing method and type filters.

Document edits invalidate coordinates and coalesce rescans using a 240 ms timer. Uncommitted PSI is retried without forcibly committing the user's document. Each request carries a generation and document modification stamp; stale results are discarded. The maximum scan size is 1.2 million characters, 120,000 visited nodes and 4,000 declarations per file.

## Mapping and rendering

Markers use logical source line positions, scaled across the height of the overview. Overlapping markers form ordered groups. A group's list provides individual navigation even when several declarations share pixels. The minimap samples large files across the document, draws syntax-colored character positions and caches a bitmap until text, size or relevant color changes. It represents logical source lines rather than a pixel-exact rendering of folded or wrapped content. The visible rectangle is derived from the editor's current logical positions.

The toolbar is a Swing child of the navigation panel, with a fixed 24-pixel control size and an adaptive single-row or stacked layout. Its reserved height is excluded from document geometry and hit testing. The panel returns unused width to the editor while keeping a 24-pixel recovery rail when both views are hidden. The IDE-managed options are shared across editor instances, including split editors. Disabling bookmarks invalidates pending scan generations and prevents new scans; disabling the minimap releases its cached image.

The panel keeps scroll and caret changes separate from document changes, so navigation does not trigger a new PSI traversal. Timers and listeners are removed when an editor closes or CodeTabs is disabled.

## Git change components

`core.GitChangeRange` and `core.GitChangeSnapshot` validate current logical intervals and explicit deletion boundaries, independently of native VCS APIs. `core.GitChangeLayout` projects validated ranges using `MinimapLayout`, calculates collision masks and indexes a bounded number of tooltip representatives per row. `ide.git.GitChangeOverlay` paints the projected data without consulting VCS or changing the syntax bitmap.

`ide.git.GitChangeContext` and `ide.git.GitChangeRequests` represent comparison identity and bounded acquisition state, including shared subscriptions, generation invalidation, concurrency limits and readiness retries. They do not create native listeners, timers or workers. The application-owned `GitChangeCoordinator` admits visible editor demand, shares subscriptions by project and document, schedules bounded worker requests and publishes only current results. Native callbacks invalidate an epoch and enqueue an EDT refresh; they never read ranges. `NativeGitProvider` uses optional reflective access to the existing changelist or simple tracker and cached Git revision metadata, and rejects unsupported tracker kinds and mismatched paths or revisions. It resolves changelist readiness on the public base or extended API and requires a pinned native revision cache hit whose decoded text matches the tracker base before accepting native ranges. No revision is loaded by the adapter. `GitNativeRanges` validates native coordinates against the normalized document and cached base, without computing a diff. The Git preference remains independent of semantic and minimap preferences. The adapter relies on the native tracker's base lifecycle and event delivery, which require runtime verification.

## Privacy

The plugin operates on the local document and the existing IDE models. It does not open network connections automatically, send telemetry, collect analytics, read credentials or modify source code. Author links open in the system browser only on explicit user action. Preferences are stored by the IDE's PropertiesComponent. Build-time network access is used only for build tooling and SDK retrieval.
