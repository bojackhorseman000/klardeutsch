from pathlib import Path
import shutil
import sys

root = Path(sys.argv[1]).resolve()
out = Path(sys.argv[2]).resolve()
out.mkdir(parents=True, exist_ok=True)
html = (root / 'index.html').read_text(encoding='utf-8')
bridge = (root / 'android/native-speech.js').read_text(encoding='utf-8')
for old, new in [
    ("'speechSynthesis' in window", "'KlarDeutschSpeech' in window"),
    ('window.speechSynthesis', 'window.KlarDeutschSpeech'),
    ('new SpeechSynthesisUtterance(', 'new window.KlarDeutschUtterance('),
    ('      setupPwaManifest();', '      // Offline assets provided by the Android package.'),
]:
    assert old in html, f'Missing expected source: {old}'
    html = html.replace(old, new)
assert html.count('<script>') == 1
html = html.replace('<script>', '<script>\n' + bridge + '\n</script>\n<script>', 1)
backup = "      document.getElementById('btn-export-json').addEventListener('click', () => {"
assert backup in html
html = html.replace(backup, backup + "\n        AndroidBridge.saveBackup(JSON.stringify(state, null, 2), 'klardeutsch-backup-' + todayKey() + '.json');\n        return;", 1)
init = '      renderHeader();\n      renderPractice();\n    })();'
assert init in html
html = html.replace(init, '''
      window.__nativePause = () => {
        stopAllAudio();
        if (isRecording && mediaRecorder) {
          try { mediaRecorder.stop(); } catch (e) {}
        }
      };
      renderHeader();
      renderPractice();
    })();''', 1)
(out / 'index.html').write_text(html, encoding='utf-8')
for filename in ['icon-192.png', 'icon-512.png', 'manifest.json']:
    shutil.copyfile(root / filename, out / filename)
