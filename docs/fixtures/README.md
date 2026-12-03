# Language fixtures

Open these files in PhpStorm with CodeTabs enabled and the relevant language support active. Set both visibility filters to enabled and compare the source-ordered semantic markers against the lists below. Detailed includes the Essential markers plus the additional entries. Repeated labels refer to separate source positions. Modern syntax and embedded code require corresponding PSI support in the IDE.

| File | Essential markers, in source order | Additional Detailed markers |
| --- | --- | --- |
| `NavigationSample.js` | `UserService`, `constructor()`, `load()`, `create()`, `#validate()`, `name()` (getter), `name()` (setter), `initialize()`, `start()`, `stop()`, `save()`, `load()` | `local()`, `inner()`, `save()` within `localApi` |
| `NavigationSample.mjs` | `initialize()`, `start()` | None |
| `NavigationSample.cjs` | `initialize()`, `start()` | None |
| `NavigationSample.sass` | `@mixin flex-center`, `@function spacing($size)`, `%base`, `.container, .wrapper`, `@media (max-width: 768px)`, `.container`, `@keyframes fade` | `.navigation`, `&:hover` |
| `NavigationSample.scss` | `@mixin flex-center`, `@function spacing($size)`, `%base`, `.container, .wrapper`, `@media (max-width: 768px)`, `.container`, `@keyframes fade` | `.navigation`, `&:hover`, `.item-#{$local}` |
| `NavigationSample.css` | `body`, `.container`, `.button, .button-primary`, `@media (max-width: 768px)`, `.container`, `@supports (display: grid)`, `.grid`, `@layer components`, `.card`, `@container (width > 300px)`, `.card`, `@keyframes fade`, `@font-face`, `.outer` | `&:hover` |
| `NavigationSample.html` | `head`, `style`, `.card`, `body`, `#site-header`, `nav`, `main`, `#hero`, `article`, `aside`, `#contact`, `dialog`, `template`, `footer`, `script`, `initialize()`, `start()` | `#item` twice, `#email`, `#template-item` |
| `NavigationSampleMixed.php` | `Service`, `load()`, `validate()`, `render_page()`, `#page`, `section`, `style`, `.card`, `@media (max-width: 768px)`, `.card`, `script`, `initialize()`, `start()` | `#content` |

`NavigationSample.php` and `NavigationSample.ts` are regression fixtures: compare their results with the preceding version on the same IDE. The density preference must not change their original PHP or TypeScript declarations. HTML landmarks in PHP are additional markers.

## Verification

- Click every marker and verify the source line, folding behavior and transient highlight. Move the caret inside nested structures and confirm that the innermost visible structure is active.
- Switch density modes, disable private methods and disable types. Stylesheet mixins and directives must not disappear when the type or private-method filters change.
- Confirm that ordinary variables, callbacks, comments, strings, CSS properties, statement-only directives and keyframe steps do not produce markers. The nested SCSS property block is not a selector.
- Edit names, delete rules, add declarations and temporarily leave braces, indentation or tags incomplete. Confirm that valid declarations refresh without exceptions or invalid navigation.
- Minify a copy of the CSS fixture to one line; all discovered rules must remain separately selectable in collision groups. Repeat with long selector lists, empty files and documents above the scan size limit.
- Switch editor themes, split editors, all four view combinations and label modes. Restart the IDE and verify density persistence.
- Repeat with language support disabled where the IDE allows it. Missing language capabilities must not prevent the remaining providers or the generic minimap from working.

Record the exact PhpStorm build and the supported syntax before marking a language verified. The fixtures specify expected behavior; they are not evidence of a completed IDE run.
