# Compatibility

## Installation policy

The plugin descriptor specifies `since-build="133"` and deliberately omits `until-build`. PhpStorm 7.1.4, released in 2014, was build 133.1777. The Java bytecode target is version 50 (Java 6), using JDK 8's compiler.

This policy avoids arbitrary upper build limits. It does not ensure that all later IDE releases retain the APIs or editor layout used by the plugin. The baseline SDK is a compile-time dependency, not a requirement to install that specific PhpStorm version.

## Verification matrix

| Target IDE | Intended status | Runtime validation |
| --- | --- | --- |
| PhpStorm 7.1.x / build 133 | Historical baseline | Pending |
| PhpStorm 8.x / 2014 | Targeted | Pending |
| PhpStorm 2016.x–2019.x | Targeted | Pending |
| PhpStorm 2020.x–2023.x | Targeted | Pending |
| PhpStorm 2024.x–2026.x | Targeted | Pending |
| Future releases | Installation not artificially capped | Not verified |

Core, toolbar and semantic provider tests are independent of PhpStorm. The provider tests exercise synthetic syntax structures, not a real IDE parser. No specific IDE build is certified for the new language coverage until the runtime checklist passes. The CI build is configured to compile against PhpStorm 7.1.4 (or the 7.1.5 build-133 fallback) and validate the installation archive. The manual runtime checks below remain necessary before claiming support for a particular release.

## Runtime acceptance checklist

- Install the distribution from disk and restart; confirm there are no plugin loading errors.
- Open `docs/fixtures/NavigationSample.php` and verify each named declaration has an appropriate marker. Comments and string literals containing function-like text must not create markers.
- Click a method outside the visible viewport; verify caret placement, scrolling and line highlighting.
- Collapse the method's enclosing class or block; navigate to the method and confirm expansion.
- Edit, rename, add and remove methods. Verify live updates after the editor commits the document.
- Resize and split the editor; verify proportional positioning, viewport synchronization and grouping.
- Test a very small editor and a file with densely spaced methods; choose any declaration from a group.
- Switch light/dark schemes, restart and verify persisted settings.
- Use the toolbar to cycle through all four view combinations. Verify that hidden views reclaim their width and the narrow recovery rail remains usable.
- Switch compact/expanded modes, open native settings from the toolbar and toggle the plugin off/on. Confirm that toolbar changes synchronize across split editors and persist after restart.
- Edit the document with bookmarks disabled, then re-enable them and verify that the current declarations are restored. Check that short templates remain compact and pointer navigation excludes the toolbar.
- Close the editor/project; confirm no plugin exceptions or retained panels in IDE diagnostics.
- Open each language fixture listed in [Language fixtures](fixtures/README.md), compare the actual marker lists in both density modes, and verify the mixed template. Repeat with syntax edits, invalid input and unavailable language support.
- Verify density changes across split editors, persistence after restart, filter isolation, and the author links in native settings and plugin metadata.
- Verify existing partial TypeScript recognition where the IDE supports it.
- Test an editor with another right-side accessory; CodeTabs must not replace that accessory.

## Known boundaries

- The panel attaches only to compatible Swing editor containers with an available right-side slot. An existing native or third-party minimap may occupy that slot.
- Language-specific tabs depend on the named declaration types exposed by the installed language plugin. JavaScript, CSS, Sass, SCSS and HTML semantic providers depend on the available PSI structures. Modern constructs and embedded languages may not be recognized on older IDEs; separate injected fragments without host coordinates are not scanned. JSON and expanded TypeScript support are outside this scope. Other file types retain the generic syntax minimap where available.
- The minimap uses logical document coordinates and bounded sampling, not exact visual lines after folding or soft wrapping.
- Automatic Git acquisition is conditional on the native changelist or simple tracker, independently matching cached HEAD content, cached Git revision metadata and required listener APIs. Unsupported or ambiguous contexts render no Git overlay. The standalone tests do not establish IDE Git compatibility; automatic acquisition, lifecycle events and staging behavior require runtime verification. Inspection, search-result and persistent manual bookmark overlays remain outside the feature scope.
- Files beyond the scan size limit omit semantic tabs, and very large files are sampled in the minimap.
- Older versions may require the IDE to be restarted after plugin installation or removal.

References: [Build number ranges](https://plugins.jetbrains.com/docs/intellij/build-number-ranges.html), [PhpStorm 7.1.4 release announcement](https://blog.jetbrains.com/phpstorm/2014/08/phpstorm-7-1-4-support-registration-of-jetbrains-products-using-jetbrains-account/).
