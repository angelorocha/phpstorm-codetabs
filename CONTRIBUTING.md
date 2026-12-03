# Contributing

Before submitting a change, open an issue for substantial behavior or compatibility changes. Keep pull requests focused and provide the affected PhpStorm versions when relevant.

- Use English for source code, comments, messages and documentation.
- Preserve the Java 6 bytecode baseline and avoid unnecessary runtime dependencies.
- Keep editor reads and writes within the platform's threading rules. Dispose listeners and timers with the editor lifecycle.
- Add core tests for mapping and grouping changes and describe manual IDE verification for UI changes.
- Run `gradle clean check buildPlugin` before submitting a pull request.

Use concise commit messages (for example, `fix: preserve marker order in dense files`). By contributing, you agree that your contribution is licensed under the project's MIT License.
