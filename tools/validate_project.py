from pathlib import Path
import re, sys
root=Path(__file__).resolve().parents[1]
errors=[]
required=[
 root/'settings.gradle.kts', root/'build.gradle.kts', root/'gradle.properties',
 root/'app/build.gradle.kts', root/'.github/workflows/build.yml',
 root/'app/src/main/AndroidManifest.xml',
 root/'app/src/main/java/uz/mindprotocol/MainActivity.kt',
 root/'app/src/main/java/uz/mindprotocol/Task.kt',
 root/'app/src/main/java/uz/mindprotocol/TaskRepository.kt',
 root/'app/src/main/java/uz/mindprotocol/TaskBank.kt',
 root/'app/src/main/java/uz/mindprotocol/ExplanationBank.kt',
 root/'app/src/main/java/uz/mindprotocol/AudioManager.kt',
]
for f in required:
    if not f.exists(): errors.append(f'missing: {f.relative_to(root)}')
manifest=(root/'app/src/main/AndroidManifest.xml').read_text(errors='ignore')
if 'android.permission.INTERNET' in manifest: errors.append('INTERNET permission must not be present')
main=(root/'app/src/main/java/uz/mindprotocol/MainActivity.kt').read_text(errors='ignore')
audio=(root/'app/src/main/java/uz/mindprotocol/AudioManager.kt').read_text(errors='ignore')
tasks=(root/'app/src/main/java/uz/mindprotocol/TaskBank.kt').read_text(errors='ignore')
gradle=(root/'app/build.gradle.kts').read_text(errors='ignore')
workflow=(root/'.github/workflows/build.yml').read_text(errors='ignore')
if 'onBackPressed(' in main: errors.append('deprecated onBackPressed() found')
if 'jvmTarget = "17"' not in gradle or 'sourceCompatibility = JavaVersion.VERSION_17' not in gradle or 'targetCompatibility = JavaVersion.VERSION_17' not in gradle:
    errors.append('Java/Kotlin JVM target mismatch risk: Java/Kotlin must both target 17')
if '@JvmName("setMusicEnabledExplicit")' not in audio or '@JvmName("setSfxEnabledExplicit")' not in audio:
    errors.append('AudioManager setter clash protection missing')
if 'actions/upload-artifact@v4' not in workflow or 'app/build/outputs/apk/debug/app-debug.apk' not in workflow:
    errors.append('GitHub Actions APK artifact upload is missing')
ids=[int(x) for x in re.findall(r'Task\(id\s*=\s*(\d+)',tasks)]
if sorted(ids)!=list(range(1,101)): errors.append(f'Task IDs must be exactly 1..100; got {len(ids)} tasks')
# Extract balanced Task(...) expressions and validate basic option structure.
blocks=[]; i=0
while True:
    m=re.search(r'Task\s*\(',tasks[i:])
    if not m: break
    st=i+m.start(); j=st+tasks[st:].find('('); depth=0; in_str=False; esc=False; end=None
    for k in range(j,len(tasks)):
        c=tasks[k]
        if in_str:
            if esc: esc=False
            elif c=='\\': esc=True
            elif c=='"': in_str=False
        else:
            if c=='"': in_str=True
            elif c=='(': depth+=1
            elif c==')':
                depth-=1
                if depth==0: end=k+1; break
    if end is None: errors.append('unterminated Task(...) block'); break
    blocks.append(tasks[st:end]); i=end
if len(blocks)!=100: errors.append(f'Expected 100 Task blocks, found {len(blocks)}')
for n,b in enumerate(blocks,1):
    for field in ('ru','en','uz','ruOptions','enOptions','uzOptions'):
        if re.search(rf'\b{field}\s*=\s*""',b): errors.append(f'task {n}: empty {field}')
    for field in ('ruOptions','enOptions','uzOptions'):
        mm=re.search(rf'{field}\s*=\s*listOf\((.*?)\)\s*,\s*(?:enOptions|uzOptions|correct|seconds)',b,re.S)
        if not mm: errors.append(f'task {n}: missing {field}'); continue
        opts=re.findall(r'"((?:\\.|[^"\\])*)"',mm.group(1))
        if len(opts)<4: errors.append(f'task {n}: {field} has {len(opts)} options')
    cm=re.search(r'\bcorrect\s*=\s*(\d+)',b)
    if not cm or not 0<=int(cm.group(1))<4: errors.append(f'task {n}: invalid correct index')
if errors:
    print('VALIDATION FAILED')
    for e in errors: print('-',e)
    sys.exit(1)
print('MIND Protocol structural QA: PASS')
print('100 task records, 4+ options, valid answer indices, offline manifest, JVM 17 alignment, AudioManager clash protection, APK artifact upload: OK')
