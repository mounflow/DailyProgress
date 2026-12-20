#!/usr/bin/env python3
"""真机验证的小工具：按文字/内容描述找节点并点击，截图。

用法（在工程根目录）：
  python3 tools/device.py dump [关键词]     # 打印匹配的节点（不给关键词就打印全部）
  python3 tools/device.py tap <关键词>      # 点击第一个匹配的节点（text 或 content-desc 包含关键词）
  python3 tools/device.py type <ASCII 文本> # 输入 ASCII 文本（adb input text 不支持中文）
  python3 tools/device.py key <KEYCODE>     # 例如 KEYCODE_BACK
  python3 tools/device.py shot <编号-名称>  # 截图到 docs/screenshots/<编号-名称>.png
"""
import os, re, subprocess, sys, time
import xml.etree.ElementTree as ET

ADB = os.path.expanduser('~/Android/Sdk/platform-tools/adb')
ROOT = os.getcwd()
SHOTS = os.path.join(ROOT, 'docs', 'screenshots')


def adb(*args, binary=False, timeout=60):
    r = subprocess.run([ADB, *args], capture_output=True, timeout=timeout)
    return r.stdout if binary else r.stdout.decode('utf-8', 'replace')


def nodes():
    adb('shell', 'uiautomator', 'dump', '/sdcard/dp-ui.xml')
    xml = adb('exec-out', 'cat', '/sdcard/dp-ui.xml')
    xml = xml[xml.find('<hierarchy'):] if '<hierarchy' in xml else xml
    out = []
    for n in ET.fromstring(xml).iter('node'):
        text, desc = n.get('text') or '', n.get('content-desc') or ''
        m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds') or '')
        if not m:
            continue
        x1, y1, x2, y2 = map(int, m.groups())
        out.append({'text': text, 'desc': desc, 'cx': (x1 + x2) // 2, 'cy': (y1 + y2) // 2,
                    'clickable': n.get('clickable') == 'true', 'enabled': n.get('enabled') != 'false'})
    return out


def match(keyword):
    return [n for n in nodes() if keyword in n['text'] or keyword in n['desc']]


def tap(keyword, wait=20):
    end = time.time() + wait
    while True:
        hits = match(keyword)
        if hits:
            n = hits[0]
            adb('shell', 'input', 'tap', str(n['cx']), str(n['cy']))
            return n
        if time.time() > end:
            raise SystemExit(f'找不到节点：{keyword}')
        time.sleep(0.5)


def main():
    cmd, *args = sys.argv[1:]
    if cmd == 'dump':
        kw = args[0] if args else ''
        for n in match(kw):
            print(f"({n['cx']},{n['cy']}) text={n['text']!r} desc={n['desc']!r} clickable={n['clickable']} enabled={n['enabled']}")
    elif cmd == 'tap':
        n = tap(args[0])
        print(f"tapped ({n['cx']},{n['cy']}) text={n['text']!r} desc={n['desc']!r}")
    elif cmd == 'type':
        adb('shell', 'input', 'text', args[0].replace(' ', '%s'))
    elif cmd == 'key':
        adb('shell', 'input', 'keyevent', args[0])
    elif cmd == 'shot':
        os.makedirs(SHOTS, exist_ok=True)
        path = os.path.join(SHOTS, args[0] + '.png')
        with open(path, 'wb') as f:
            f.write(adb('exec-out', 'screencap', '-p', binary=True))
        print('wrote', path)
    else:
        print(__doc__)


if __name__ == '__main__':
    main()
