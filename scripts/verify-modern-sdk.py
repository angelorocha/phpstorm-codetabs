#!/usr/bin/env python3
"""Compile against a pinned real IDE; emit class ownership and binary signatures."""
import os
import pathlib
import subprocess
import sys
import zipfile

EXPECTED = 'PS-261.26222.71'
OWNERS = '''com.intellij.openapi.project.Project
com.intellij.openapi.vfs.VirtualFile
com.intellij.openapi.vcs.ProjectLevelVcsManager
com.intellij.openapi.vcs.AbstractVcs
com.intellij.openapi.vcs.FileStatus
com.intellij.openapi.vcs.FilePath
com.intellij.openapi.vcs.changes.ChangeListManager
com.intellij.openapi.vcs.changes.ChangeListManagerEx
com.intellij.openapi.vcs.changes.Change
com.intellij.openapi.vcs.changes.ContentRevision
com.intellij.openapi.vcs.history.VcsRevisionNumber
com.intellij.openapi.vcs.impl.LineStatusTrackerManager
com.intellij.openapi.vcs.impl.LineStatusTrackerManager$Listener
com.intellij.openapi.vcs.impl.LineStatusTrackerManager$Companion
com.intellij.openapi.vcs.impl.LineStatusTrackerManagerI
com.intellij.openapi.vcs.ex.LineStatusTrackerI
com.intellij.openapi.vcs.ex.Range
com.intellij.openapi.vcs.ex.ChangelistsLocalLineStatusTracker
com.intellij.openapi.vcs.ex.SimpleLocalLineStatusTracker
com.intellij.openapi.vcs.ex.LineStatusTrackerListener
com.intellij.openapi.vcs.impl.ContentRevisionCache
com.intellij.openapi.vcs.impl.ContentRevisionCache$UniqueType
com.intellij.openapi.vcs.VcsKey
com.intellij.vcsUtil.VcsUtil
com.intellij.vcsUtil.VcsImplUtil
com.intellij.openapi.vcs.changes.ChangeListListener
com.intellij.openapi.vcs.FileStatusListener
com.intellij.util.messages.Topic
com.intellij.util.messages.MessageBus
com.intellij.util.messages.MessageBusConnection
git4idea.GitContentRevision
git4idea.GitRevisionNumber
git4idea.GitVcs
git4idea.repo.GitRepositoryManager
git4idea.repo.GitRepository
git4idea.repo.GitRepositoryChangeListener
git4idea.status.GitChangeProvider
git4idea.status.GitRefreshListener'''.splitlines()

def main():
    if len(sys.argv) != 3:
        raise SystemExit('Usage: verify-modern-sdk.py IDE_HOME REPORT_DIR')
    ide = pathlib.Path(sys.argv[1]).resolve()
    output = pathlib.Path(sys.argv[2]).resolve()
    output.mkdir(parents=True, exist_ok=True)
    if not (ide / 'build.txt').is_file():
        raise SystemExit('SDK build.txt missing; use an extracted matching IDE distribution')
    build = (ide / 'build.txt').read_text().strip()
    if build not in (EXPECTED, EXPECTED.removeprefix('PS-')):
        raise SystemExit(f'Expected {EXPECTED}, got {build}')
    jars = sorted(set((ide / 'lib').rglob('*.jar')) | set((ide / 'plugins').rglob('*.jar')))
    if not jars:
        raise SystemExit('SDK JARs not found')
    locations = {name: [] for name in OWNERS}
    entries = {name.replace('.', '/') + '.class': name for name in OWNERS}
    for jar in jars:
        with zipfile.ZipFile(jar) as archive:
            for entry in entries.keys() & set(archive.namelist()):
                locations[entries[entry]].append(jar)
    with (output / 'signatures.txt').open('w') as report:
        report.write(f'Build: {build}\n')
        for name, owners in locations.items():
            report.write(f'\n{name}: {", ".join(str(p.relative_to(ide)) for p in owners) or "NOT FOUND"}\n')
            report.flush()
            for jar in owners:
                subprocess.run(['javap', '-public', '-s', '-classpath', str(jar), name], stdout=report, stderr=subprocess.STDOUT, check=True)
    classpath = os.pathsep.join(str(p) for p in jars)
    contract = pathlib.Path(__file__).resolve().parent / 'modern-sdk' / 'NativeApiContract.java'
    classes = output / 'classes'
    classes.mkdir(exist_ok=True)
    # An argument file avoids command length limits on large distributions.
    args = output / 'javac.args'
    def quote(value):
        return '"' + str(value).replace('\\', '\\\\').replace('"', '\\"') + '"'
    args.write_text('\n'.join(map(quote, ['-proc:none', '-encoding', 'UTF-8', '-classpath', classpath, '-d', classes, contract])))
    with (output / 'compile.txt').open('w') as log:
        result = subprocess.run(['javac', '@' + str(args)], stdout=log, stderr=subprocess.STDOUT)
    if result.returncode:
        print((output / 'compile.txt').read_text(), file=sys.stderr)
        raise SystemExit(result.returncode)
    print('Modern SDK signature contract compiled; runtime integration not tested.')

if __name__ == '__main__':
    main()
