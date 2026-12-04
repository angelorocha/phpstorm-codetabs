# Changelog

## [1.3.0]

### Added

- Immutable Git change ranges, bounded minimap projection and an independent Swing overlay renderer with collision-aware lanes and tooltips.
- A bounded acquisition state machine with explicit comparison provenance, generation invalidation, shared document subscriptions and readiness limits.
- Persistent `Show Git changes` preference and dependency-free tests for the Git change components.
- Automatic native changelist tracker acquisition, shared editor subscriptions and event-driven overlay refresh for eligible tracked files.
- Validation of cached revision identity and native range coordinates before publication.

### Fixed

- Resolve native tracker event subscriptions through the manager API and support public Kotlin companion topic access.
- Expose the current Git acquisition state in the options menu without reading file contents or contacting Git during menu rendering.

### Availability

- Native acquisition is enabled for the compatible changelist tracker only. Staging-area-specific trackers, new files, uncertain paths and ambiguous ranges are suppressed. Automatic acquisition and event delivery require IDE runtime verification before release.
- The existing semantic navigation and minimap remain independent of these components.

## [1.2.0]

### Added

- Semantic navigation providers for JavaScript, Sass, SCSS, CSS and HTML, with integrated source-order navigation in mixed-language documents.
- Essential and Detailed density modes with persistent native settings.
- Author credits in plugin metadata, settings and documentation.
- Semantic provider tests and navigation fixtures for the supported language families.

### Changed

- Separate stylesheet semantic categories from PHP and JavaScript visibility filters while retaining the existing marker palette.
- Preserve partial TypeScript recognition, PHP navigation and independent minimap controls.

### Compatibility

- Language-specific recognition depends on the PSI capabilities of the installed IDE. See the compatibility checklist for runtime verification and known limits.

## [1.1.0]

### Added

- Independent, persistent minimap and semantic bookmark toggles in an editor-side toolbar.
- A compact recovery rail when both views are hidden, with adaptive horizontal or vertical controls.
- A quick options menu for label display, native settings and restoring the default view.
- Headless Swing tests covering toolbar actions, synchronization and adaptive layout.

### Changed

- Suspend new semantic scans when bookmarks are hidden, discard obsolete scan results and release cached minimap images when the minimap is disabled.
- Reserve toolbar height consistently for rendering, viewport mapping and pointer navigation.

## [1.0.1]

### Fixed

- Keep short files and mixed PHP/HTML templates at a compact minimap scale instead of stretching rows to the full editor height.
- Hide the unused semantic bookmark column when no visible declarations are available, and retain the previous column width while a document rescan is pending.
- Suppress the viewport overlay when the complete document is visible.
- Align minimap rendering, viewport bounds, semantic anchors and pointer navigation with the same document geometry. Ignore clicks in the empty area below the overview.

## [1.0.0]

### Added

- Automatic semantic bookmarks for named PHP declarations and supported JavaScript/TypeScript declarations.
- Compact and expanded tabs, declaration grouping, active declaration highlighting and hover signatures.
- Click-to-navigate, fold expansion and a brief target-line highlight.
- Optional syntax-colored minimap with viewport highlighting, click navigation and drag scrolling.
- Theme-aware rendering, persistent settings, a global toggle and per-editor panels.
- Automated compilation, core tests, versioned plugin ZIP packaging, checksum generation and GitHub Releases.

### Compatibility

- Intended installation range starts at platform build 133, with no upper bound in the descriptor.
- Runtime compatibility across individual IDE releases requires verification; see `docs/COMPATIBILITY.md`.
