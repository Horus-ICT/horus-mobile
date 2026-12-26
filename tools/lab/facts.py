import sys,glob,os,hashlib
from loguru import logger; logger.remove()
from androguard.core.apk import APK
NS='{http://schemas.android.com/apk/res/android}'
os.makedirs(sys.argv[2],exist_ok=True)
for p in sorted(glob.glob(sys.argv[1]+'/*.apk')):
    n=os.path.basename(p)[:-4]
    try:
        a=APK(p); m=a.get_android_manifest_xml(); pk=a.get_package(); app=m.find('application'); c=[]
        full=lambda x: pk+x if x.startswith('.') else (x if '.' in x else pk+'.'+x)
        if app.get(NS+'name'): c.append(full(app.get(NS+'name')))
        b=set()
        for t in('activity','service','receiver','provider'):
            for x in app.findall(t):
                if not x.get(NS+'splitName'): c.append(full(x.get(NS+'name')))
                b.add((t,x.get(NS+'permission')))
        f=''.join('1' if k in b else '0' for k in (('service','android.permission.BIND_ACCESSIBILITY_SERVICE'),('service','android.permission.BIND_NOTIFICATION_LISTENER_SERVICE'),('receiver','android.permission.BIND_DEVICE_ADMIN')))
        cert=[hashlib.sha1(d).hexdigest().upper() for d in (a.get_certificates_der_v3() or a.get_certificates_der_v2() or [x.dump() for x in a.get_certificates()])]
        rows=[pk,(a.get_app_name() or pk).replace('\n',' '),'\t'.join(sorted(a.get_permissions())),f,'\t'.join(cert),hashlib.sha256(open(p,'rb').read()).hexdigest(),'','',p]+c
        open(f'{sys.argv[2]}/{n}.facts','w').write('\n'.join(rows))
    except Exception as e: print('unreadable',n,repr(e)[:150])
