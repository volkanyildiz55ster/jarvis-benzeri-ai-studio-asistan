import base64, os
os.chdir(os.path.dirname(os.path.abspath(__file__)))
F='yazi-tipi/'
R={'latin-ext':'U+0100-02BA,U+1E00-1E9F,U+20A0-20C0','latin':'U+0000-00FF,U+0131,U+0152-0153,U+02BB-02BC,U+02C6,U+02DA,U+02DC,U+2000-206F,U+20AC,U+2122,U+2212'}
font=''.join("@font-face{font-family:Saira;font-weight:100 900;font-stretch:50%% 125%%;font-display:block;src:url(data:font/woff2;base64,%s) format('woff2');unicode-range:%s}\n"%(base64.b64encode(open(F+f'saira-{k}-wdth-normal.woff2','rb').read()).decode(),u) for k,u in R.items())
r=lambda n:open(n,encoding='utf-8').read()
h=r('page.html').replace('/*FONTS*/',font).replace('/*CSS*/',r('app.css')).replace('/*JS*/',"'use strict';\n"+r('core.js')+r('app.js'))
open('../jarvis/index.html','w',encoding='utf-8').write(h); print(len(h))
