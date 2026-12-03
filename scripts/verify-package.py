#!/usr/bin/env python3
"""Validate the distribution layout, descriptor and Java 6 bytecode target."""
import io
import sys
import zipfile
import xml.etree.ElementTree as ET
from pathlib import PurePosixPath

path, version = sys.argv[1:]
with zipfile.ZipFile(path) as archive:
    names = archive.namelist()
    assert all(PurePosixPath(name).parts[0] == 'CodeTabs' for name in names)
    jars = [name for name in names if name.endswith('.jar')]
    assert jars == ['CodeTabs/lib/codetabs.jar'], jars
    with zipfile.ZipFile(io.BytesIO(archive.read(jars[0]))) as jar:
        root = ET.fromstring(jar.read('META-INF/plugin.xml'))
        assert root.findtext('id') == 'dev.codetabs.phpstorm'
        assert root.findtext('version') == version
        compatibility = root.find('idea-version').attrib
        assert compatibility == {'since-build': '133'}, compatibility
        classes = [n for n in jar.namelist() if n.endswith('.class')]
        assert classes and all(n.startswith('dev/codetabs/') for n in classes)
        assert 'dev/codetabs/ide/CodeTabsComponent.class' in classes
        for name in classes:
            data = jar.read(name)
            assert data[:4] == b'\xca\xfe\xba\xbe'
            assert int.from_bytes(data[6:8], 'big') <= 50, name
print('Distribution validation passed.')
