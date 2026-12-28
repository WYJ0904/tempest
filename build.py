"""Build against local unmodified Minecraft and Fabric API binaries. Python 3.10+."""
import os, json, subprocess, zipfile, sys, shutil
from pathlib import Path
BASE=Path(__file__).resolve().parent
MC=Path(os.environ.get('MC_HOME',Path(os.environ['APPDATA'])/'.minecraft'))
V=Path(os.environ.get('MC_VERSION_DIR',MC/'versions'/'26.4.1-Fabric 0.20.1'))
JDK=Path(os.environ.get('TEMPEST_JDK',MC/'runtime'/'java-runtime-epsilon'))/'bin'
def libraries():
    jars=[V/(V.name+'.jar')]
    for lib in json.loads((V/(V.name+'.json')).read_text(encoding='utf-8-sig'))['libraries']:
        name=lib['name'].split(':')
        if len(name)>3 and name[3]!='natives-windows': continue
        if name[1]=='java-objc-bridge': continue
        group,artifact,version=name[:3]
        path=lib.get('downloads',{}).get('artifact',{}).get('path',f"{group.replace('.','/')}/{artifact}/{version}/{artifact}-{version}.jar")
        file=MC/'libraries'/path
        if not file.exists(): raise FileNotFoundError(file)
        jars.append(file)
    return jars
def build(root,output,extra=()):
    dest=root/'build'
    dest.mkdir(exist_ok=True)
    api=next((V/'mods').glob('fabric-api-0.170.0+26.4.1.jar'))
    cp=libraries()+list(extra)
    with zipfile.ZipFile(api) as z:
        for item in z.namelist():
            if item.startswith('META-INF/jars/') and item.endswith('.jar'):
                f=dest/Path(item).name
                f.write_bytes(z.read(item))
                cp.append(f)
    classes=dest/'classes'
    if classes.exists(): shutil.rmtree(classes)
    classes.mkdir()
    args=['-proc:none','--release','25','-encoding','UTF-8','-d',str(classes),'-classpath',os.pathsep.join(map(str,cp)),*map(str,(root/'src').rglob('*.java'))]
    (dest/'args.txt').write_text('\n'.join('"'+a.replace('\\','/')+'"' for a in args),encoding='utf-8')
    subprocess.run([JDK/'javac.exe','@'+str(dest/'args.txt')],check=True)
    with zipfile.ZipFile(output,'w',zipfile.ZIP_DEFLATED) as z:
        for folder in (classes,root/'resources'):
            for f in folder.rglob('*'):
                if f.is_file(): z.write(f,f.relative_to(folder))
    print(output)
if __name__=='__main__':
    import sys
    build(BASE,BASE/'Tempest-1.0.0.jar')
    if '--qa' in sys.argv:
        build(BASE/'qa',BASE/'build/tempest-lab.jar')
