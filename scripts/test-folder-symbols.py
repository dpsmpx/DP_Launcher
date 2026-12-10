#!/usr/bin/env python3
"""Check all generator labels resolve to bundled vector art (game genres share Games)."""
from pathlib import Path
import re, xml.etree.ElementTree as ET
from build_app_categories import LABELS
root=Path(__file__).resolve().parents[1]
src=(root/'app/src/main/java/com/dpsmpx/dplauncher/FolderIconDrawable.kt').read_text()
res=root/'app/src/main/res/drawable'
for key in set(LABELS)|{'generic','new','archive','media','maps','news'}:
    k='games' if key.startswith('game_') else key
    assert f'"{k}" to Art(' in src,k
    p=res/f'folder_symbol_{k}.xml'
    assert ET.parse(p).getroot().tag=='vector',k
print('All catalog category keys covered by folder resources')
