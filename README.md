# CodeTabs for PhpStorm

<img src="src/main/resources/META-INF/pluginIcon.svg" alt="CodeTabs" width="64" align="right">

**Every method. One click away.**

CodeTabs is a lightweight code navigation plugin for PhpStorm. It adds automatic, clickable bookmarks to the side of the editor, turning the structure of a source file into a visual index. An optional syntax-colored minimap provides additional context without replacing the native scrollbar.

## Features

- Semantic bookmarks for named PHP classes, interfaces, traits, functions and methods, including constructors and visibility-based colors.
- JavaScript classes, named functions, methods and callable bindings; existing partial TypeScript recognition.
- Stylesheet selectors, mixins, functions and structural rules in Sass, SCSS and CSS.
- HTML landmarks and literal ID-bearing elements, including supported markup and embedded code in PHP templates.
- Essential and Detailed semantic bookmark density, with integrated navigation across supported languages in a single file.
- One-click navigation to declarations, including expansion of folded regions and temporary line highlighting.
- Proportional marker placement, automatic collision grouping and a selectable list of grouped declarations.
- Compact tabs or expanded labels, with signature and line-number tooltips.
- Optional syntax-colored minimap with a viewport indicator, click-to-scroll and drag navigation.
- Independent toolbar toggles for the minimap and semantic bookmarks, with persistent preferences and a compact recovery rail when both are hidden.
- Independent panels for split editors, editor color-scheme integration, local settings and a global toggle.

## Installation

1. Open the repository's **Releases** page and download `CodeTabs-<version>.zip` from the release assets, not the source-code archive.
2. In PhpStorm, open **Settings / Preferences > Plugins** and select **Install Plugin from Disk** from the plugin menu.
3. Select the downloaded ZIP without extracting it. Keep the ZIP until installation and restart have completed.
4. Restart PhpStorm when prompted.
5. Open a source file. CodeTabs appears on the right side of a supported editor.

No additional runtime, account or external service is required.

## Usage

Click a colored tab to move to its declaration. A tab containing a symbol count opens a list of nearby declarations. Hover over a tab to inspect its name and location. Click or drag inside the minimap to scroll through the file. The highlighted tab follows the primary caret. Short files use a compact overview at the top of the panel; files without visible declarations do not reserve space for bookmark labels. The viewport outline is hidden when the entire document is visible.

Use the minimap and bookmark icons at the top of the panel to toggle either view instantly. Both controls remain available in a narrow 24-pixel rail when the views are hidden. In narrow panels the controls stack vertically. The three-dot menu offers compact/expanded bookmarks, a shortcut to settings and a default-view reset. Preferences are shared across editors and persist across restarts. The bookmark toggle does not change your individual symbol filters.

Use **Settings > Editor > CodeTabs** to adjust the panel, switch to compact mode, hide private methods or classes, or turn off either view. You can also right-click the panel to change its display mode. Use **View > Show CodeTabs**, or search for that action through Find Action, to toggle the entire panel.

Choose **Semantic bookmark density** in the native settings. Detailed (the default) includes nested JavaScript callables, nested stylesheet selectors and HTML elements with literal IDs. Essential focuses on major declarations and structural landmarks. PHP and the existing TypeScript behavior are unaffected by density. Language recognition depends on the installed IDE language PSI; unsupported syntax retains the generic minimap where available.

### Git change navigation availability

**Show Git changes** enables automatic added (green), modified (blue) and deleted (red) indicators for eligible tracked files when the installed IDE exposes the compatible native changelist or simple line-status tracker. The strip is independent of the semantic bookmarks and syntax minimap. Hover over an indicator for its line information. Unsupported trackers, missing or mismatched pinned HEAD content or revision metadata and unavailable native services leave the minimap unchanged. The staging-area-specific tracker, new files and uncertain rename or line-ending cases are not supported by this adapter. Runtime verification of automatic acquisition and event delivery is pending.

## Compatibility

The installation descriptor declares platform build `133` as its lower bound, with no upper build limit. The build targets the Java 6 bytecode format to accommodate historical IDE runtimes. The intended compatibility range starts with the 2014 PhpStorm generation; it is not a claim that every release has been tested.

See [Compatibility](docs/COMPATIBILITY.md) for the verification status, editor integration constraints and test matrix. A successful package build does not prove runtime compatibility with every IDE version.

## Development

The release build runs on GitHub Actions. For a local build, install Gradle 8.14.3, JDK 17 (to run Gradle), JDK 8 (to compile the plugin), and an extracted PhpStorm 7.1.x SDK. See [Development](docs/DEVELOPMENT.md) for commands and [Architecture](docs/ARCHITECTURE.md) for implementation details.

The release pipeline compiles the plugin, runs core tests, verifies the distribution structure and Java bytecode, generates a SHA-256 checksum, creates a version tag and publishes the installation ZIP to GitHub Releases.

## Contributing

Issues and pull requests are welcome. See [Contributing](CONTRIBUTING.md) and the [Security Policy](SECURITY.md).

## Author

Angelo Rocha — [Website](https://angelorocha.com.br) · [LinkedIn](https://www.linkedin.com/in/angelorocha/)

## License

CodeTabs is distributed under the [MIT License](LICENSE). PhpStorm and IntelliJ Platform are JetBrains products. CodeTabs is an independent plugin and is not affiliated with or endorsed by JetBrains.
